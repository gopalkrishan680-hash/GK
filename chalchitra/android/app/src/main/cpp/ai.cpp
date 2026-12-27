// On-device text generation with llama.cpp. Built as a JNI library for the app and, with AI_CLI, as a test program.
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
#include <algorithm>
#include <atomic>
#include <functional>
#include <string>
#include <thread>
#include <vector>
#include "ggml-backend.h"
#include "llama.h"

static llama_model *model = nullptr;
static llama_context *ctx = nullptr;
static std::atomic<bool> stopping{false};
static std::vector<llama_token> cached;     // tokens already in the context, so a shared prompt start is not read twice

static void unload() {
    if (ctx) llama_free(ctx);
    if (model) llama_model_free(model);
    ctx = nullptr; model = nullptr; cached.clear();
}

static std::string load(const std::string &path, int threads) {
    unload();
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    model = llama_model_load_from_file(path.c_str(), mp);
    if (!model) return "The AI model file could not be opened";
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = 8192; cp.n_batch = 512; cp.n_ubatch = 512;
    cp.n_threads = threads; cp.n_threads_batch = threads;
    cp.abort_callback = [](void *) { return stopping.load(); };
    ctx = llama_init_from_model(model, cp);
    if (!ctx) { unload(); return "Not enough free memory for this AI model"; }
    return "";
}

// Length of the longest prefix of s that does not end in the middle of a UTF-8 character
static size_t whole(const std::string &s) {
    size_t i = s.size();
    for (int back = 1; back <= 4 && back <= (int) s.size(); back++) {
        unsigned char c = s[s.size() - back];
        if ((c & 0xC0) == 0x80) continue;
        int need = c >= 0xF0 ? 4 : c >= 0xE0 ? 3 : c >= 0xC0 ? 2 : 1;
        return need > back ? i - back : i;
    }
    return i;
}

// on(kind, text): kind 0 = reading progress in percent, 1 = new text
static std::string generate(const std::string &prompt, const std::string &grammar, int maxTokens, float temp, const std::function<void(int, const std::string &)> &on) {
    if (!ctx) return "The AI model is not loaded";
    stopping = false;
    const llama_vocab *vocab = llama_model_get_vocab(model);
    std::vector<llama_token> tok(prompt.size() + 8);
    int n = llama_tokenize(vocab, prompt.c_str(), (int) prompt.size(), tok.data(), (int) tok.size(), false, true);
    if (n < 0) return "The request could not be read";
    tok.resize(n);
    const int room = (int) llama_n_ctx(ctx) - n - 8;
    if (room < 256) return "This project is too long for the AI. Try a shorter one";
    maxTokens = std::min(maxTokens, room);

    size_t same = 0;
    while (same < cached.size() && same + 1 < tok.size() && cached[same] == tok[same]) same++;
    if (same < cached.size() && !llama_memory_seq_rm(llama_get_memory(ctx), 0, (llama_pos) same, -1)) same = 0;
    if (same == 0) llama_memory_clear(llama_get_memory(ctx), true);
    cached.resize(same);
    for (size_t i = same; i < tok.size(); i += 256) {
        int k = (int) std::min<size_t>(256, tok.size() - i);
        if (llama_decode(ctx, llama_batch_get_one(&tok[i], k))) { llama_memory_clear(llama_get_memory(ctx), true); cached.clear(); return stopping ? "stopped" : "The AI ran out of memory"; }
        cached.insert(cached.end(), tok.begin() + i, tok.begin() + i + k);
        on(0, std::to_string((i + k) * 100 / tok.size()));
    }

    llama_sampler *sm = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (!grammar.empty()) {
        llama_sampler *g = llama_sampler_init_grammar(vocab, grammar.c_str(), "root");
        if (!g) { llama_sampler_free(sm); return "Internal error: bad grammar"; }
        llama_sampler_chain_add(sm, g);
    }
    llama_sampler_chain_add(sm, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sm, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(sm, llama_sampler_init_temp(temp));
    llama_sampler_chain_add(sm, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string pending, err;
    bool ended = false;
    for (int i = 0; i < maxTokens && !stopping; i++) {
        llama_token t = llama_sampler_sample(sm, ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) { ended = true; break; }
        char buf[256];
        int len = llama_token_to_piece(vocab, t, buf, sizeof buf, 0, false);
        if (len > 0) pending.append(buf, len);
        size_t w = whole(pending);
        if (w) { on(1, pending.substr(0, w)); pending.erase(0, w); }
        if (llama_decode(ctx, llama_batch_get_one(&t, 1))) { if (!stopping) err = "The AI ran out of memory"; break; }
        cached.push_back(t);
    }
    llama_sampler_free(sm);
    if (stopping) { llama_memory_clear(llama_get_memory(ctx), true); cached.clear(); return "stopped"; }
    if (!err.empty()) return err;
    return ended ? "" : "The answer got too long and was cut off. Ask for something shorter";
}

#ifdef AI_CLI
#include <chrono>
#include <cstdio>
#include <fstream>
#include <sstream>
// ai <model> <grammar file or -> <prompt file>...   prints each answer to <prompt file>.out
int main(int argc, char **argv) {
    llama_log_set([](ggml_log_level l, const char *t, void *) { if (l >= GGML_LOG_LEVEL_ERROR) fputs(t, stderr); }, nullptr);
    auto read = [](const char *p) { std::ifstream f(p); std::stringstream s; s << f.rdbuf(); return s.str(); };
    std::string e = load(argv[1], 4);
    if (!e.empty()) { puts(e.c_str()); return 1; }
    std::string g = std::string(argv[2]) == "-" ? "" : read(argv[2]);
    for (int i = 3; i < argc; i++) {
        std::ofstream out(std::string(argv[i]) + ".out"); int n = 0; auto t0 = std::chrono::steady_clock::now(), t1 = t0;
        e = generate(read(argv[i]), g, 3500, 0.4f, [&](int k, const std::string &s) { if (k) { if (!n++) t1 = std::chrono::steady_clock::now(); out << s << std::flush; } });
        auto sec = [](auto a, auto b) { return std::chrono::duration<double>(b - a).count(); };
        printf("%s: %s, read %.1fs, %d tokens in %.1fs\n", argv[i], e.empty() ? "ok" : e.c_str(), sec(t0, t1), n, sec(t1, std::chrono::steady_clock::now())); fflush(stdout);
    }
    unload();
}
#else
#include <android/log.h>
#include <jni.h>
static std::string str(JNIEnv *env, jbyteArray a) {
    std::string s(env->GetArrayLength(a), 0);
    env->GetByteArrayRegion(a, 0, (jsize) s.size(), reinterpret_cast<jbyte *>(&s[0]));
    return s;
}
static jbyteArray bytes(JNIEnv *env, const std::string &s) {
    jbyteArray a = env->NewByteArray((jsize) s.size());
    env->SetByteArrayRegion(a, 0, (jsize) s.size(), reinterpret_cast<const jbyte *>(s.data()));
    return a;
}
extern "C" JNIEXPORT void JNICALL Java_app_chalchitra_studio_Ai_init(JNIEnv *env, jclass, jbyteArray dir) {
    llama_log_set([](ggml_log_level l, const char *t, void *) { if (l >= GGML_LOG_LEVEL_WARN) __android_log_write(ANDROID_LOG_WARN, "ChalchitraAI", t); }, nullptr);
    ggml_backend_load_all_from_path(str(env, dir).c_str());     // picks the fastest CPU build for this phone
    llama_backend_init();
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_app_chalchitra_studio_Ai_load(JNIEnv *env, jclass, jbyteArray path) {
    int cores = (int) std::thread::hardware_concurrency();
    return bytes(env, load(str(env, path), std::max(2, std::min(4, cores - 2))));
}
extern "C" JNIEXPORT void JNICALL Java_app_chalchitra_studio_Ai_unload(JNIEnv *, jclass) { unload(); }
extern "C" JNIEXPORT void JNICALL Java_app_chalchitra_studio_Ai_stop(JNIEnv *, jclass) { stopping = true; }
extern "C" JNIEXPORT jbyteArray JNICALL Java_app_chalchitra_studio_Ai_generate(JNIEnv *env, jclass, jbyteArray prompt, jbyteArray grammar, jint max, jfloat temp, jobject listener) {
    jmethodID m = env->GetMethodID(env->GetObjectClass(listener), "on", "(I[B)V");
    return bytes(env, generate(str(env, prompt), str(env, grammar), max, temp, [&](int kind, const std::string &s) {
        jbyteArray a = bytes(env, s);
        env->CallVoidMethod(listener, m, kind, a);
        env->DeleteLocalRef(a);
    }));
}
#endif
