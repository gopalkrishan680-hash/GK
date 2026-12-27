// Prompts and output grammar for the on-device model. Shared by the app and by test/ai.js.
import { PLACES, PEOPLE, MOODS, PROPS } from './direct.js';
import { mend } from './lint.js';
import { factsFor } from './facts.js';
import { SCULPTS, BUILT, WORLDS } from './stage-names.js';

const MODELS = { human: 'plain person', prince: 'Indian prince or archer (Rama, Arjuna, Krishna)', giant: 'huge crowned man with mace (king, demon, Ravana, Bhima)', vanara: 'monkey warrior with mace (Hanuman)', vishnu: 'blue four-armed god', ganesha: 'elephant-headed god', demonhead: 'giant crowned demon head', boar: 'boar', turtle: 'turtle', fish: 'golden horned fish', serpent: 'many-headed cobra', elephant: 'elephant', whale: 'whale', trex: 'dinosaur', mountain: 'rocky mountain', goldmountain: 'golden mountain', tower: 'skyscraper', galaxy: 'spiral galaxy', pillar: 'endless pillar of light', earth: 'Earth', moon: 'Moon or small rocky body', mars: 'Mars', jupiter: 'Jupiter', saturn: 'Saturn', venus: 'Venus', neptune: 'Neptune or Uranus', sun: 'Sun or yellow star', redgiant: 'red star', bluestar: 'blue or white star' };
const alt = l => l.map(x => `"\\"${x}\\""`).join(' | ');
export const FILM_GRAMMAR = `root ::= "{\\"title\\":" str ",\\"music\\":" music ",\\"shots\\":[" title ("," (giant | fact)){2,10} ("," lineup)? "," ending "]}"
title ::= "{\\"type\\":\\"title\\",\\"world\\":" world ",\\"model\\":" model ",\\"title\\":" str ",\\"subtitle\\":" str ",\\"say\\":" long "}"
giant ::= "{\\"type\\":\\"giant\\",\\"name\\":" str ",\\"about\\":" str ",\\"model\\":" model ",\\"world\\":" world ",\\"size\\":" size ",\\"say\\":" long "}"
fact ::= "{\\"type\\":\\"fact\\",\\"title\\":" str ",\\"subtitle\\":" str ",\\"model\\":" model ",\\"world\\":" world ",\\"say\\":" long "}"
lineup ::= "{\\"type\\":\\"lineup\\",\\"world\\":" world ",\\"title\\":" str ",\\"say\\":" long "}"
ending ::= "{\\"type\\":\\"ending\\",\\"world\\":" world ",\\"model\\":" model ",\\"title\\":" str ",\\"subtitle\\":" str ",\\"say\\":" long "}"
music ::= "\\"epic\\"" | "\\"calm\\"" | "\\"space\\"" | "\\"tension\\""
world ::= ${alt(WORLDS)}
model ::= ${alt([...SCULPTS, ...BUILT])}
size ::= "\\"\\"" | "\\"infinite\\"" | "\\"" [1-9] [0-9]{0,2} ("," [0-9] [0-9] [0-9]){0,2} ("." [0-9]{1,2})? " " (("thousand" | "million" | "billion") " ")? ("mm" | "cm" | "m" | "km" | "feet" | "light years" | "yojanas") "\\""
str ::= "\\"" ch* "\\""
long ::= "\\"" ch* "\\""
ch ::= [^"\\\\\\x00-\\x1F]
`;
const chat = (system, turns) => `<|im_start|>system\n${system}<|im_end|>\n` + turns.map(([r, t]) => `<|im_start|>${r}\n${t.replaceAll('<|im_', '<| im_')}<|im_end|>\n`).join('') + '<|im_start|>assistant\n<think>\n\n</think>\n\n';

const FILM_SYSTEM = `You write storyboards for short 3D films as JSON. The app renders them with real relative scale, a measuring ruler, music and a narrator.
Shot types:
- title: opening. giant: shows one subject and its size. fact: big text over a scene. lineup: all giants side by side, use it once before the ending of a size comparison. ending: closing words.
Fields: name (short), about (up to 6 words), size (real height, length or diameter as "8,849 m", "1.391 million km", "90 yojanas"; "" if size does not matter), say (1-2 short spoken sentences, no abbreviations).
Models, pick the closest look: ${Object.entries(MODELS).map(([k, v]) => k + ' = ' + v).join('; ')}.
Worlds: ${WORLDS.join(', ')}.
First decide what the user wants:
(A) a size comparison: use giant shots, start with a human, order from small to large, 5 to 8 giants, true and different sizes, then lineup and ending.
(B) a story or an explanation: use 4 to 8 fact shots (title = 1 to 4 powerful words) and at most two giant shots with size "", no lineup. Every shot moves the story forward.
Rules: Follow the user's topic exactly. name is the real name of the subject, never a model name. Do not repeat a subject. Never invent numbers. Keep say under 25 words. Use the user's language for title, about and say; if the user writes Hindi in Latin letters, write Hindi in Devanagari. If the user asks for a language, use that one.`;
const EXAMPLE = ['size of planets, 3 planets', '{"title":"How big are the planets?","music":"space","shots":[{"type":"title","world":"nebula","model":"saturn","title":"How big are the planets?","subtitle":"From Mars to Jupiter","say":"How big are the planets really? Let us put them side by side."},{"type":"giant","name":"Mars","about":"the red planet","model":"mars","world":"space","size":"6,779 km","say":"Mars, the red planet, is only half as wide as Earth."},{"type":"giant","name":"Earth","about":"our home","model":"earth","world":"space","size":"12,742 km","say":"Earth, our home. Everyone you know lives here."},{"type":"giant","name":"Jupiter","about":"the giant planet","model":"jupiter","world":"space","size":"139,820 km","say":"And Jupiter. Eleven Earths would fit across it."},{"type":"lineup","world":"nebula","title":"Side by side","say":"Here they are, side by side."},{"type":"ending","world":"sunset","model":"jupiter","title":"Look up tonight","subtitle":"Jupiter is waiting","say":"Look up tonight. One of those dots is Jupiter."}]}'];

const STORY = ['story of samudra manthan', '{"title":"The churning of the ocean","music":"epic","shots":[{"type":"title","world":"ocean","model":"goldmountain","title":"The churning of the ocean","subtitle":"How the gods won immortality","say":"Long ago, gods and demons joined hands for one prize. The nectar of immortality."},{"type":"fact","title":"The mountain","subtitle":"Mandara becomes the churning rod","model":"goldmountain","world":"clouds","say":"They pulled up Mount Mandara and set it in the ocean of milk."},{"type":"fact","title":"The tortoise","subtitle":"Vishnu holds the weight","model":"turtle","world":"underwater","say":"The mountain began to sink. So Vishnu became a tortoise, and carried it on his back."},{"type":"fact","title":"The nectar","subtitle":"worth every danger","model":"vishnu","world":"nebula","say":"At last the nectar rose from the waves, and the gods became immortal."},{"type":"ending","world":"sunset","model":"vishnu","title":"Together, they moved an ocean","subtitle":"","say":"Even enemies can move an ocean, when they pull together."}]}'];
const known = ask => { const f = factsFor(ask); return f.length ? `${ask}\n\n(Checked sizes you may use if they fit: ${f.map(([n, s, m]) => `${n} = ${s}, model ${m}`).join('; ')})` : ask; };
export const filmPrompt = ask => chat(FILM_SYSTEM, [['user', EXAMPLE[0]], ['assistant', EXAMPLE[1]], ['user', STORY[0]], ['assistant', STORY[1]], ['user', known(ask)]]);
// Only the fields the model knows about, so that notes and sources typed by the user survive (see mergeFilm)
const KEYS = { title: ['type', 'world', 'model', 'title', 'subtitle', 'say'], giant: ['type', 'name', 'about', 'model', 'world', 'size', 'say'], fact: ['type', 'title', 'subtitle', 'model', 'world', 'say'], lineup: ['type', 'world', 'title', 'say'], ending: ['type', 'world', 'model', 'title', 'subtitle', 'say'] };
export const filmChangePrompt = (spec, ask) => chat(FILM_SYSTEM, [['user', EXAMPLE[0]], ['assistant', EXAMPLE[1]], ['user', `Here is my storyboard:\n${JSON.stringify({ title: spec.title, music: spec.music, shots: spec.shots.map(s => Object.fromEntries((KEYS[s.type] || KEYS.giant).map(k => [k, s[k] ?? '']))) })}\n\nReturn the whole storyboard with this change, and keep everything else the same: ${known(ask)}`]]);

export function mergeFilm(text, old) {
  const s = JSON.parse(text), giants = s.shots.filter(x => x.type === 'giant');
  s.shots = s.shots.map(x => { x = Object.fromEntries(Object.entries(x).filter(([, v]) => v !== '')); const o = old?.shots.find(y => y.name && y.name === x.name); return o ? { ...o, ...x } : x; });
  if (!old) {
    // drop repeats, then make sure a size comparison really goes from small to large
    const names = new Set(); s.shots = s.shots.filter(x => x.type !== 'giant' || (!names.has(x.name.toLowerCase()) && names.add(x.name.toLowerCase())));
    if (giants.length && giants.every(x => x.size) && !s.shots.some(x => x.type === 'fact')) s._sort = true;
  }
  return s;
}

const CODE_SYSTEM = `You write JavaScript for an animation app. Reply with one code block only, no explanation. No imports, no DOM, no setTimeout, no fetch.
Structure for 2D:
const title = input('Title', 'Hello');   // editable by the user
video({ duration: 6, frame(t) { background('#102040', '#000'); text(title, W/2, H/2, { size: 100 }); } });
frame(t) runs for every frame, t is seconds. Everything must be computed from t. W and H are the frame size (1280x720, 720x1280 or 720x720). ctx is a canvas 2D context.
2D helpers: background(top, bottom); circle(x,y,r,color); rect(x,y,w,h,color,radius); line(x1,y1,x2,y2,color,width); lightGlow(x,y,r,color,alpha); text(str,x,y,{size,color,alpha,scale,rotate,outline,align,family}); progress(t,start,length,'out'|'in'|'inOut'|'back'|'bounce') returns 0..1; lerp(a,b,k); clamp(v,0,1); random(n) returns a fixed 0..1 number for n.
Structure for 3D:
let hero;
video({ three: true, duration: 8,
  setup() { world('mountains'); hero = cube({ size: 2, color: '#ff8800', at: [0, 1, 0] }); },
  frame(t) { hero.rotation.y = t; camera.position.set(Math.sin(t*0.3)*12, 5, Math.cos(t*0.3)*12); camera.lookAt(0, 2, 0); },
  overlay(t) { text('Hello', W/2, 90, { size: 70 }); } });
3D helpers, all return an object with position, rotation and scale: cube({size,color,at}), ball({radius,color,at,shine}), rod({radius,height,color,at}), ring({radius,thick,color,at}), group([x,y,z]) and pass in: thatGroup to put parts inside it, model(name,{height,at}), label3D(str,{at,width}). Also scene, camera, THREE.
model names: ${[...SCULPTS, ...BUILT].join(', ')}. world names: ${WORLDS.join(', ')}. world() adds sky, ground and lights.
Sound, called once at the top level: say('spoken words', seconds); sound('boom'|'whoosh'|'shine'|'click', seconds); music('epic'|'calm'|'space'|'tension').
Rules: Use only the helpers listed here, no others exist. Create all 3D objects in setup(), never in frame(). In frame(t) set every position from t, never add up from the last frame. Never use Math.random(), use random(n). Do not name a variable like a helper. In 3D, y = 0 is the ground, people are about 2 high. Keep the main object 2 to 6 units big, keep all movement within 40 units, and keep the camera 8 to 16 units from the main object, looking at it.`;
// One complete answer shows the style better than rules do
const CODE_EXAMPLE = ['3D: a car drives down a road at sunset, dust behind it', `\`\`\`js
const title = input('Title', 'The long road');
let car, wheels = [], dust = [];
music('calm'); sound('whoosh', 0.5);
video({ three: true, duration: 8,
  setup() {
    world('sunset');
    car = group([0, 0, 0]);
    cube({ size: [3, 0.8, 1.5], color: '#d02020', at: [0, 0.9, 0], in: car });
    cube({ size: [1.6, 0.7, 1.3], color: '#202830', at: [-0.2, 1.6, 0], in: car });
    for (const x of [-1, 1]) for (const z of [-0.8, 0.8]) wheels.push(ball({ radius: 0.45, color: '#111111', at: [x, 0.45, z], in: car }));
    for (let i = 0; i < 24; i++) dust.push(ball({ radius: 0.3, color: '#c8a070', at: [0, -5, 0] }));
  },
  frame(t) {
    const x = lerp(-12, 12, progress(t, 0, 8, 'inOut'));
    car.position.set(x, Math.sin(t * 20) * 0.03, 0);
    wheels.forEach(w => { w.rotation.z = -x * 2; });
    dust.forEach((d, i) => {
      const age = (t * 0.8 + i / 24) % 1;
      d.position.set(x - 1.8 - age * 4, 0.3 + age * 1.2, (random(i) - 0.5) * (1 + age * 2));
      d.scale.setScalar(0.4 + age * (1 - age) * 3);
    });
    camera.position.set(x * 0.7 + 3, 2.5, 11 - t * 0.4);
    camera.lookAt(x, 1, 0);
  },
  overlay(t) { text(title, W / 2, 110, { size: 80, alpha: progress(t, 0.5, 1) }); }
});
\`\`\``];
const example = [['user', CODE_EXAMPLE[0]], ['assistant', CODE_EXAMPLE[1]]];
export const codePrompt = ask => chat(CODE_SYSTEM, [...example, ['user', ask]]);
export const codeChangePrompt = (code, ask) => chat(CODE_SYSTEM, [...example, ['user', `This is my code:\n\`\`\`js\n${code}\n\`\`\`\nChange it: ${ask}\nReply with the complete new code.`]]);
export const codeFixPrompt = (code, error) => chat(CODE_SYSTEM, [...example, ['user', `This code fails with "${error}":\n\`\`\`js\n${code}\n\`\`\`\nReply with the complete corrected code.`]]);
export const cleanCode = t => { const m = /```(?:\w+)?\n([\s\S]*?)(?:```|$)/.exec(t); return mend((m ? m[1] : t).trim() + '\n'); };

// ---- choosing the pictures for a script ----
const opt = (key, l) => `( ",\\"${key}\\":" (${alt(l)}) )?`;
export const sceneGrammar = n => `root ::= "[" ${Array.from({ length: n }, (_, i) => `"{\\"n\\":${i + 1}" fields "}"`).join(' "," ')} "]"
fields ::= ",\\"place\\":" (${alt(PLACES.filter(p => p !== 'black'))}) ",\\"who\\":" (${alt(PEOPLE)}) ${opt('with', PEOPLE.filter(p => p !== 'crowd'))} ${opt('mood', MOODS)} ${opt('prop', PROPS)}
`;
const SCENE_SYSTEM = `You are the director of an animated video. For every numbered line of the narration choose what is on screen. Answer with JSON only.
place: where it happens. Keep the same place until the story moves. phone = someone scrolling on a phone, dark = night or loneliness, stage = wedding, speech or award.
who: the person the line is about. rohan = the hero, a young man, use him for "I", "you", "he" or if nobody is named. maa = mother, papa = father, aman = best friend, dadu = grandfather, rakesh = rich uncle, khanna = angry boss, boss = office boss, extra = any other person, crowd = many people, society.
with: a second person, only if two people are together or talk to each other.
mood: only if the line is clearly emotional. gussa = anger, jalan = jealousy, darr = fear or tension, khushi = joy or love, udaasi = sadness, loss or pain.
prop: one object that shows the idea of the line. up = growth, down = loss, broken = heartbreak, paper = result or letter, idea = solution, chat = message or talk, target = goal. Leave it out if nothing fits, and do not use the same prop twice in a row.`;
const SCENE_EXAMPLE = ['1. Rohan got his first salary.\n2. He ran home to tell his father.\n3. But his father was silent.\n4. The bank had called again.', '[{"n":1,"place":"office","who":"rohan","mood":"khushi","prop":"money"},{"n":2,"place":"room","who":"rohan","with":"papa"},{"n":3,"place":"room","who":"papa","with":"rohan","mood":"udaasi"},{"n":4,"place":"room","who":"papa","mood":"darr","prop":"phone"}]'];
export const scenePrompt = (lines, before) => chat(SCENE_SYSTEM, [['user', SCENE_EXAMPLE[0]], ['assistant', SCENE_EXAMPLE[1]], ['user', (before ? `(Before this, the place was ${before.place || 'room'}.)\n` : '') + lines.map((l, i) => `${i + 1}. ${l}`).join('\n')]]);
// Words like "office" in the script decide the place better than a small model does, so the AI only moves the story where the script says nothing.
export function applyScenes(shots, text, before) {
  const list = JSON.parse(text), ruled = shots.map(s => s.place); let place = before?.place ?? ruled[0];
  shots.forEach((s, i) => { const a = list[i]; if (!a) return; if (i ? ruled[i] !== ruled[i - 1] : !before || ruled[0] !== before.ruled) place = ruled[i]; else if (i && a.place !== list[i - 1]?.place) place = a.place; s.place = place; if (!s.talk) s.who = a.who; for (const k of ['with', 'mood', 'prop']) { if (a[k] && !(k === 'with' && (a[k] === s.who || s.who === 'crowd'))) s[k] = a[k]; else delete s[k]; } if (s.prop && s.prop === shots[i - 1]?.prop) delete s.prop; if (s.walk && !['road', 'street', 'village', 'park', 'station'].includes(s.place)) delete s.walk; });
}
