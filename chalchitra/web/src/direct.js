// Turns a script into shots: splits it, and picks place, people, mood and object for every line from its words.
// Understands Hindi, Hinglish and English. Needs no AI; the AI can improve the choice afterwards (see ai.js).
import { align, weight } from './align.js';
import { isEpic, directEpic, epicPerson, EPIC_WORLDS } from './myth.js';

export const PLACES = ['room', 'kitchen', 'balcony', 'street', 'road', 'office', 'school', 'hospital', 'park', 'shop', 'stage', 'village', 'station', 'phone', 'dark', 'black'];
export const PEOPLE = ['rohan', 'maa', 'papa', 'aman', 'dadu', 'rakesh', 'khanna', 'boss', 'extra', 'crowd'];
export const MOODS = ['gussa', 'jalan', 'darr', 'khushi', 'udaasi'];
export const PROPS = ['money', 'phone', 'book', 'paper', 'heart', 'broken', 'house', 'car', 'scooter', 'clock', 'up', 'down', 'trophy', 'brain', 'idea', 'food', 'gift', 'key', 'lock', 'camera', 'fire', 'star', 'question', 'warning', 'bag', 'laptop', 'globe', 'plane', 'medicine', 'ring', 'target', 'chat'];

// Word starts. Short ones (up to 3 letters) must match the whole word.
const table = o => Object.entries(o).map(([k, v]) => [k, v.split(' ')]);
const WHO = table({
  maa: 'maa माँ मां mummy mom mother मम्मी ammi mata माता', papa: 'papa पापा father dad पिता pita baap बाप', dadu: 'dadu dada दादा दादू grandfather nana नाना budhe बूढ़े',
  rakesh: 'rakesh राकेश chacha चाचा uncle अंकल', khanna: 'khanna खन्ना', boss: 'boss बॉस manager मैनेजर', aman: 'aman अमन dost दोस्त friend yaar यार', rohan: 'rohan रोहन',
  crowd: 'log लोग logon लोगों people bheed भीड़ duniya दुनिया samaj समाज society everyone sabhi सभी crowd' });
const PLACE = table({
  kitchen: 'kitchen रसोई rasoi किचन khana खाना cook', balcony: 'balcony बालकनी chhat छत terrace', office: 'office ऑफिस दफ्तर daftar job जॉब naukri नौकरी meeting मीटिंग boss बॉस company कंपनी salary सैलरी business बिज़नेस बिजनेस interview',
  school: 'school स्कूल college कॉलेज class क्लास exam परीक्षा pariksha result रिजल्ट रिज़ल्ट teacher टीचर padhai पढ़ाई student marks', hospital: 'hospital अस्पताल aspatal हॉस्पिटल doctor डॉक्टर bimar beemar बीमार ilaaj इलाज', park: 'park पार्क garden bagicha बगीचा ped पेड़ khel खेल',
  shop: 'shop dukaan dukan दुकान market बाज़ार बाजार bazaar mall मॉल', stage: 'stage स्टेज मंच shaadi shadi शादी wedding party पार्टी speech bhashan award', road: 'road रोड safar सफर सफ़र travel accident एक्सीडेंट highway drive',
  street: 'street gali गली sadak सड़क shehar शहर city', village: 'village gaon gaanv गांव गाँव khet खेत kisan किसान farmer', station: 'station स्टेशन train ट्रेन metro मेट्रो bus बस', phone: 'instagram इंस्टाग्राम youtube यूट्यूब whatsapp व्हाट्सएप facebook reel reels रील रील्स scroll स्क्रॉल viral वायरल',
  room: 'ghar घर home house kamra कमरा room bed bistar बिस्तर neend नींद sofa', dark: 'raat रात night andhera अंधेरा अँधेरा akela akele अकेला अकेले alone' });
const MOOD = table({
  gussa: 'gussa gusse गुस्सा गुस्से angry anger chilla चिल्ला naraz naaraz नाराज nafrat नफरत hate fight lada लड़ाई ladai', jalan: 'jalan जलन jealous jealousy irshya ईर्ष्या',
  darr: 'darr dar डर fear afraid scared khauf खौफ tension टेंशन chinta चिंता worry worried ghabra घबरा khatra खतरा danger', khushi: 'khushi khush खुशी खुश happy happiness hansi हंसी हँसी smile muskura मुस्कुरा jeet जीत success safal सफल kamyab कामयाब pyaar pyar प्यार love sukoon सुकून',
  udaasi: 'udaas udas उदास sad dukh दुख दुःख ro रो rona रोना royi roya रोया cry cried aansu आंसू आँसू dard दर्द pain maut मौत died death haar हार fail फेल akela अकेला अकेले lonely toot टूट' });
const PROP = table({
  money: 'paisa paise पैसा पैसे money rupees rupaye rupaya रुपये रुपए रुपया lakh लाख crore करोड़ salary सैलरी bank बैंक loan लोन ameer अमीर rich gareeb गरीब dollar', phone: 'phone फोन फ़ोन mobile मोबाइल call कॉल instagram reel reels', book: 'book kitab kitaab किताब padh पढ़ padhai पढ़ाई study', paper: 'result रिजल्ट रिज़ल्ट marksheet मार्कशीट exam परीक्षा letter चिट्ठी report',
  broken: 'breakup ब्रेकअप dhokha धोखा toot टूट bewafa', heart: 'pyaar pyar प्यार love dil दिल heart rishta रिश्ता rishte रिश्ते', house: 'ghar घर house makaan मकान', scooter: 'scooter स्कूटर bike बाइक', car: 'car कार gaadi गाड़ी', clock: 'time टाइम samay समय waqt वक्त वक़्त ghante घंटे minute मिनट hour hours late',
  up: 'badh बढ़ growth profit फायदा fayda increase grow success सफल kamyab कामयाब', down: 'ghat घट loss nuksan nuksaan नुकसान gir गिर decrease fail फेल', trophy: 'jeet जीत win winner award trophy ट्रॉफी first', brain: 'dimag dimaag दिमाग brain mind soch सोच think psychology', idea: 'idea आइडिया tarika तरीका trick solution secret राज raaz', food: 'khana खाना food roti रोटी chai चाय coffee bhook भूख',
  gift: 'gift गिफ्ट tohfa तोहफा birthday जन्मदिन janamdin surprise', key: 'chabi चाबी key', lock: 'password lock ताला tala band बंद security', camera: 'camera कैमरा photo फोटो video वीडियो youtube यूट्यूब', fire: 'aag आग fire jal जल', star: 'sapna sapne सपना सपने dream star sitara सितारा famous mashhoor मशहूर',
  question: 'kyun kyon क्यों kya क्या kaise कैसे why how what kaun कौन sawal सवाल question', warning: 'khatra खतरा danger galti गलती mistake warning savdhan सावधान dhyan ध्यान', bag: 'bag बैग travel safar सफर', laptop: 'laptop लैपटॉप computer कंप्यूटर coding कोडिंग software internet इंटरनेट online ऑनलाइन', globe: 'duniya दुनिया world desh देश india इंडिया भारत bharat', plane: 'plane flight videsh विदेश canada', medicine: 'dawa dawai दवा दवाई medicine doctor डॉक्टर bimar बीमार health सेहत',
  ring: 'shaadi shadi शादी wedding marriage sagai सगाई', target: 'goal target lakshya लक्ष्य focus फोकस', chat: 'message मैसेज msg chat baat बात bola बोला boli बोली kaha कहा said whatsapp' });
// 3D figures and planets. [model, world, words]
const THREED = [['vanara', 'mountains', 'hanuman हनुमान bajrang बजरंग'], ['ganesha', 'temple', 'ganesh गणेश ganpati गणपति'], ['vishnu', 'nebula', 'vishnu विष्णु narayan नारायण'], ['prince', 'mountains', 'arjun अर्जुन krishna कृष्ण shriram श्रीराम'], ['giant', 'city', 'ravan रावण rakshas राक्षस kumbhkaran कुंभकर्ण bhima भीम'],
  ['elephant', 'forest', 'elephant hathi haathi हाथी'], ['whale', 'underwater', 'whale व्हेल'], ['turtle', 'underwater', 'turtle tortoise kachhua कछुआ कछुए'], ['fish', 'underwater', 'fish machhli मछली'], ['serpent', 'forest', 'snake saanp सांप साँप cobra naag नाग'], ['trex', 'forest', 'dinosaur डायनासोर'],
  ['earth', 'space', 'earth prithvi पृथ्वी dharti धरती'], ['moon', 'space', 'moon चाँद चांद chandrama चंद्रमा'], ['mars', 'space', 'mars mangal मंगल'], ['sun', 'space', 'sun suraj सूरज surya सूर्य'], ['jupiter', 'space', 'jupiter brihaspati बृहस्पति'], ['saturn', 'space', 'saturn shani शनि'], ['galaxy', 'nebula', 'galaxy universe brahmand ब्रह्मांड antariksh अंतरिक्ष space'],
  ['mountain', 'snow', 'mountain pahad पहाड़ himalaya हिमालय everest एवरेस्ट'], ['tower', 'city', 'skyscraper burj बुर्ज']];

const words = s => String(s).toLowerCase().match(/[\p{L}\p{M}\p{N}]+/gu) || [];
const hit = (w, stem) => stem.length <= 3 || (/^[a-z]+$/.test(stem) && stem.length <= 4) ? w === stem : w.startsWith(stem);
const find = (list, ws) => { for (const w of ws) for (const [k, stems] of list) if (stems.some(s => hit(w, s))) return k; return null; };
const three = ws => { for (const w of ws) for (const [model, world, s] of THREED) if (s.split(' ').some(x => hit(w, x))) return { model, world }; return null; };
const SPEAKER = s => find(WHO.filter(([k]) => k !== 'crowd'), words(s)) || epicPerson(s) || (/^(extra|aadmi|aurat|आदमी|औरत)$/i.test(s.trim()) ? 'extra' : null);

// ---- reading the script ----
const clock = s => { const m = /(?:(\d+):)?(\d+):(\d+)[.,](\d+)/.exec(s); return m ? (+m[1] || 0) * 3600 + +m[2] * 60 + +m[3] + +`0.${m[4]}` : null; };
export function readSrt(text) {
  if (!/\d\s*-->\s*\d/.test(text)) return null;
  return text.replace(/\r/g, '').split(/\n\s*\n/).map(b => { const L = b.split('\n'), i = L.findIndex(l => l.includes('-->')); if (i < 0) return null; const [a, z] = L[i].split('-->').map(clock), t = L.slice(i + 1).join(' ').replace(/<[^>]+>/g, '').trim(); return a === null || z === null || !t ? null : { text: t, from: a, to: z, hard: /[.!?।॥…]["'”’]?$/.test(t) }; }).filter(Boolean);
}
// -> pieces { text, hard, who?, hint? }. "Papa: ..." names a speaker, [office, angry] is a direction that is not spoken, # starts a title.
export function readScript(text) {
  const srt = readSrt(text); if (srt) { srt.forEach(p => { const m = /^([^:]{2,18}):\s+(.+)$/s.exec(p.text), who = m && SPEAKER(m[1]); if (who) { p.who = who; p.text = m[2]; } }); return { pieces: srt, timed: true, title: '' }; }
  const lines = text.replace(/\r/g, '').split('\n').map(l => l.trim()), names = {}, pieces = []; let title = '', hint = '';
  const tag = /^([\p{L}\p{M}][\p{L}\p{M} .]{1,18})\s*[::]\s*(?=\S)/u;
  for (const l of lines) { const m = tag.exec(l); if (m) names[m[1].toLowerCase()] = (names[m[1].toLowerCase()] || 0) + 1; }
  for (let l of lines) {
    if (/^#+\s/.test(l)) { title ||= l.replace(/^#+\s*/, ''); continue; }
    if (/^title\s*:/i.test(l)) { title ||= l.replace(/^title\s*:\s*/i, ''); continue; }
    l = l.replace(/^[-*•]\s+/, '').replace(/\*\*?|__/g, '');
    let who = null, name = null; const m = tag.exec(l);
    if (m) { const known = SPEAKER(m[1]); if (/^(narrat|voice|vo\b|नैरेट|scene|hook|intro|outro)/i.test(m[1])) l = l.slice(m[0].length); else if (known || names[m[1].toLowerCase()] > 1) { who = known || 'extra'; name = known ? null : m[1].trim(); l = l.slice(m[0].length); } }
    // directions apply to the words that follow
    for (const part of l.split(/(\[[^\]]*\])/)) {
      if (/^\[/.test(part)) { hint = part.slice(1, -1); continue; }
      for (const s of part.match(/(?:[^.!?।॥…]|[.](?=\d)|(?<=\b(?:Mr|Mrs|Dr|Rs|St|vs))[.])+[.!?।॥…]*["'”’)]*/gu) || []) {
        const bits = s.trim().split(/(?<=[,;:،—–])\s+|\s+(?=[—–-]\s)/).filter(b => /[\p{L}\p{N}]/u.test(b));
        bits.forEach((b, i) => { pieces.push({ text: b.trim(), hard: i === bits.length - 1, ...(who ? { who, name } : {}), ...(hint ? { hint } : {}) }); hint = ''; });
      }
    }
  }
  return { pieces, timed: false, title };
}
// Very long pieces are cut so that the picture can change while they are spoken
export function chop(pieces, limit = 34) {
  return pieces.flatMap(p => {
    const n = p.from === undefined ? Math.ceil(weight(p.text) / limit) : Math.ceil((p.to - p.from) / 6), ws = p.text.split(/\s+/); if (n < 2 || ws.length < n * 2) return [p];
    const out = []; for (let i = 0; i < n; i++) out.push({ ...p, text: ws.slice(Math.round(i * ws.length / n), Math.round((i + 1) * ws.length / n)).join(' '), hard: p.hard && i === n - 1, ...(i ? { hint: undefined } : {}) });
    if (p.from !== undefined) { const W = out.map(o => weight(o.text)), all = W.reduce((a, b) => a + b); let t = p.from; out.forEach((o, i) => { o.from = t; t += (p.to - p.from) * W[i] / all; o.to = t; }); }
    return out;
  });
}

// ---- choosing pictures ----
export function direct(shots, look = 'mix') {
  // the person named most often carries the story; Rohan does if nobody is named
  const named = {}; for (const s of shots) for (const w of words(s.say)) { const k = find(WHO, [w]); if (k && k !== 'crowd') named[k] = (named[k] || 0) + 1; }
  const main = named.rohan || !Object.keys(named).length ? 'rohan' : Object.entries(named).sort((a, b) => b[1] - a[1])[0][1] > 2 ? Object.entries(named).sort((a, b) => b[1] - a[1])[0][0] : 'rohan';
  let place = 'room', held = 0, lastProp = '', lastModel = '', lastSpeaker = '';
  shots.forEach((s, i) => {
    const ws = words(s.say), h = words(s.hint || ''), all = [...h, ...ws], p3 = look !== 'story' && three(all);
    if (look === '3d' && (!p3 || s.speaker)) {
      // people of today in 3D: who speaks, how they feel and the nearest place that exists in 3D
      const as = k => ({ rakesh: 'papa', khanna: 'boss', extra: 'man', crowd: null })[k] === undefined ? k : ({ rakesh: 'papa', khanna: 'boss', extra: 'man', crowd: null })[k], names = [...new Set(ws.map(w => find(WHO, [w])).filter(Boolean))], who = s.speaker || names[0] || main;
      const seen = find(PLACE, h) || find(PLACE, ws); if (seen) place = seen; s.type = 'epic'; s.world = EPIC_WORLDS.find(w => h.includes(w)) || { street: 'city', road: 'city', office: 'city', shop: 'city', station: 'city', phone: 'city', school: 'ashram', park: 'ashram', village: 'ashram', balcony: 'city', dark: 'city', stage: 'palace' }[place] || 'sunset';
      if (who === 'crowd') s.group = 'praja'; s.who = as(who) || as(main); const o = s.speaker ? (lastSpeaker && lastSpeaker !== who ? lastSpeaker : who !== main ? main : names.find(x => x !== who)) : names.find(x => x !== who); if (o && as(o) && as(o) !== s.who) s.with = as(o); lastSpeaker = s.speaker || '';
      const mood = MOODS.find(x => h.includes(x)) || find(MOOD, h) || find(MOOD, ws); if (mood) s.mood = mood; if (/money|gold/.test(find(PROP, ws) || '')) s.item = 'gold';
      s.act = s.speaker ? 'talk' : mood === 'udaasi' ? 'grieve' : mood === 'darr' ? 'shock' : /सोच|soch|think|thought/i.test(s.say) ? 'think' : /(गया|गई|आया|आई|चला|पहुंचा|gaya|aaya|went|came|walk)/i.test(s.say) ? 'walk' : s.with ? 'talk' : ['stand', 'proud', 'think'][i % 3];
    } else if (p3 && !s.speaker) {
      const m = p3 || {}; s.type = 'fact'; const world = m.world || ['sunset', 'mountains', 'city', 'ocean', 'clouds', 'forest', 'desert', 'nebula'][Math.floor(i / 2) % 8];
      if (m.model && m.model !== lastModel) s.model = m.model; else if (m.model) s.model = m.model; else if (find(WHO, ws) || i % 3 === 0) s.model = 'human';
      lastModel = m.model || ''; s.world = world;
    } else {
      s.type = 'scene';
      const seen = find(PLACE, h) || PLACES.find(x => h.includes(x)) || find(PLACE, ws); if (seen) { place = seen; held = 0; } else if (++held > 6 && ['phone', 'dark', 'stage', 'hospital'].includes(place)) { place = 'room'; held = 0; }
      const names = [...new Set(ws.map(w => find(WHO, [w])).filter(Boolean))], hinted = PEOPLE.find(x => h.includes(x)) || find(WHO, h), subject = find(WHO, ws.slice(0, 2));
      const who = s.speaker || hinted || subject || (names[0] === 'crowd' ? 'crowd' : main);
      s.place = place; s.who = who; const mood = MOODS.find(x => h.includes(x)) || find(MOOD, h) || find(MOOD, ws) || (/(नौकरी|जॉब|naukri|job) (चली|छूट|chali|chhut|gayi)|lost (his|her|my|the) job/i.test(s.say) ? 'udaasi' : null); if (mood) s.mood = mood;
      // two people when the line names two
      const other = s.speaker ? (lastSpeaker && lastSpeaker !== who ? lastSpeaker : who !== main ? main : names.find(x => x !== who && x !== 'crowd')) : names.find(x => x !== who && x !== 'crowd') || (names.length && who !== main && who !== 'crowd' && i % 2 ? main : '');
      if (other && who !== 'crowd') s.with = other; lastSpeaker = s.speaker || '';
      const prop = PROPS.find(x => h.includes(x)) || find(PROP, ws); if (prop && (prop !== lastProp || h.length)) s.prop = prop; lastProp = prop || '';
      if (/\b(chal|chala|chalte|walk|walking|gaya|jaa|nikal)\w*|चल|निकल|गया/iu.test(s.say) && ['road', 'street', 'village', 'park', 'station'].includes(place)) s.walk = true;
    }
    // a number is worth showing
    const n = /(?:₹|\$|Rs\.?\s?)\s?[\d,.]*\d(?:\s?(?:lakh|crore|लाख|करोड़|k|million|billion))?|\d[\d,.]*\s?(?:%|percent|प्रतिशत|lakh|crore|लाख|करोड़|million|billion|km|kg|रुपये|रुपए|rupaye|rupees|dollars?|minutes?|मिनट|महीने|mahine|months?|साल|saal|years?|din|दिन|days?|ghante|घंटे|hours?)/iu.exec(s.say);
    if (n) s[s.type === 'fact' ? 'title' : 'big'] = n[0].trim();
    delete s.hint; delete s.speaker;
  });
  return shots;
}
const strong = [MOOD, PROP].flatMap(t => t.flatMap(x => x[1]));
// Marks at most two important words of a caption for the yellow highlight
export function mark(text) { let n = 0; return text.split(/\s+/).map(w => { const x = words(w)[0]; if (!x || n > 1 || !(/\d/.test(w) || (x.length > 2 && strong.some(s => s.length > 3 && !/^(kya|क्या|baat|बात|kaha|कहा|what|bola|बोला)/.test(s) && hit(x, s))))) return w; n++; return `*${w}*`; }).join(' '); }

// text + voiceover samples -> film spec. Without samples the phone reads the text.
export function makeStory({ text, title, look, samples, rate }) {
  const r = readScript(text), epic = isEpic(text); let pieces = chop(r.pieces, epic ? 26 : 34); if (!pieces.length) throw new Error('The script has no text');
  if (samples && !r.timed) align(pieces, samples, rate).forEach(([a, b], i) => { pieces[i].from = a; pieces[i].to = b; });
  // pieces become shots of about 2.5 to 6 seconds; a new sentence or speaker is the best place to cut
  const len = p => p.from === undefined ? weight(p.text) / 5.2 : p.to - p.from, shots = []; let cur = null;
  for (const p of pieces) {
    const L = cur ? cur.len + len(p) : 0;
    if (cur && !p.hint && cur.name === (p.name || undefined) && cur.speaker === (p.who || undefined) && (epic ? L < 5 && (cur.hard ? cur.len < 1.6 && !epicPerson(p.text) : cur.len < 1.5 || L < 3.4) : L < 6 && (cur.len < 2.2 || (!cur.hard && L < 4.5)))) { cur.say += ' ' + p.text; cur.len = L; cur.stop = p.to; cur.hard = p.hard; continue; }
    cur = { type: 'scene', say: p.text, len: len(p), hard: p.hard, start: p.from, stop: p.to, hint: p.hint, speaker: p.who, name: p.name || undefined }; if (p.who) cur.talk = true; shots.push(cur);
  }
  const speakers = shots.map(s => s.speaker), opening = shots[0].hard && !shots[0].hint;
  if (epic) directEpic(shots); else direct(shots, look);
  title = (title || r.title || '').trim(); const count = {};
  shots.forEach((s, i) => { delete s.len; delete s.hard; if (s.name === undefined) delete s.name; if (speakers[i]) s.talk = true; for (const k of ['start', 'stop']) if (s[k] === undefined) delete s[k]; else s[k] = +s[k].toFixed(2); if (s.mood) count[s.mood] = (count[s.mood] || 0) + 1; });
  // the channel opens with one line on black and ends with the big title
  if (look !== '3d' && !epic && shots.length > 3 && opening && shots[0].type === 'scene' && !shots[0].talk && shots[0].say.split(/\s+/).length <= 16) { const { say, start, stop } = shots[0]; shots[0] = { type: 'scene', place: 'black', say, ...(start === undefined ? {} : { start, stop }) }; }
  if (title) shots.push(look === '3d' || epic ? { type: 'ending', world: 'sunset', title } : { type: 'scene', place: 'black', big: title, seconds: 4 });
  const heavy = (count.darr || 0) + (count.gussa || 0) + (count.jalan || 0), light = (count.khushi || 0) + (count.udaasi || 0);
  return { title: title || shots[0].say.split(/\s+/).slice(0, 6).join(' '), music: look === '3d' || epic ? 'epic' : heavy > light ? 'tension' : 'calm', ...(samples || r.timed ? { voiceover: true } : {}), shots };
}
// Fits an existing film to another recording. Only the shots that have words can be placed.
export function retime(spec, samples, rate) {
  const said = spec.shots.filter(s => s.say); if (!said.length) return false;
  if (spec.shots.some((s, i) => !s.say && i < spec.shots.length - 1)) return false;
  // a shot can hold several phrases with pauses between them, so phrases are matched, not whole shots
  const pieces = said.flatMap((s, i) => { const bits = s.say.match(/(?:[^.!?।॥…,;]|[.,](?=\d))+[.!?।॥…,;]*["'”’)]*/gu)?.filter(b => /[\p{L}\p{N}]/u.test(b)) || [s.say]; return bits.map(b => ({ i, text: b.trim(), hard: /[.!?।॥…]["'”’)]*$/.test(b.trim()) })); });
  said.forEach(s => { delete s.start; });
  align(pieces, samples, rate).forEach(([a, b], k) => { const s = said[pieces[k].i]; s.start ??= +a.toFixed(2); s.stop = +b.toFixed(2); });
  spec.voiceover = true; return true;
}
