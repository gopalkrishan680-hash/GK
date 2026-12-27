// The old stories: who is who, what they carry and where things happen. Reads a script line by line and
// follows the story: who acts, who speaks inside quotes, who "he" is, who is in disguise and who gives what to whom.
const list = s => s.split(' ');
const R = '#f0c090';
// model = sculpted figure, tint = other colours for [skin, gold, cloth, hair, eye, pupil, second cloth, jewel]
export const CAST = {
  karna: { name: 'KARNA', label: 'Karna', model: 'karna', tag: '#e08a1c', words: 'karna karn कर्ण radheya राधेय', home: 'riverbank' },
  surya: { name: 'SURYADEV', label: 'Suryadev', model: 'deva', tint: ['#e8a050', , '#e8641a', '#5a2a10', , , '#c03a1a', '#ff3a10'], glow: .16, glowColor: '#ff9a30', halo: 2, tall: 1.12, tag: '#ffb030', words: 'surya suryadev suryadeva सूर्य सूर्यदेव सूर्यनारायण', home: 'dream', god: 1 },
  indra: { name: 'INDRA', label: 'Indra', model: 'deva', glow: .1, glowColor: '#a8c8ff', halo: 1, tall: 1.05, item: 'vajra', tag: '#5a8cff', words: 'indra indradev indradeva इंद्र इन्द्र इंद्रदेव इन्द्रदेव देवराज', home: 'heaven', god: 1 },
  brahmin: { name: 'BRAHMIN', label: 'Brahmin', model: 'brahmin', item: 'staff', tag: '#b8a070', words: 'brahmin brahman ब्राह्मण ब्राम्हण भिक्षुक पुजारी पंडित sudama सुदामा', home: 'riverbank' },
  arjun: { name: 'ARJUN', label: 'Arjun', model: 'archer', item: 'bow', tag: '#3a7ae0', words: 'arjun arjuna अर्जुन पार्थ गांडीवधारी', home: 'battlefield' },
  krishna: { name: 'KRISHNA', label: 'Krishna', model: 'krishna', glow: .06, tag: '#f0b020', words: 'krishna कृष्ण श्रीकृष्ण कान्हा kanha govind गोविंद माधव वासुदेव', home: 'palace', god: 1 },
  ram: { name: 'SHRI RAM', label: 'Ram', model: 'archer', item: 'bow', tint: ['#5a8cc0', , '#e8a020', , , , '#a4483a', '#c8301c'], tag: '#e8a020', words: 'ram rama shriram राम श्रीराम रामजी रघुनाथ', home: 'ashram', god: 1 },
  laxman: { name: 'LAXMAN', label: 'Laxman', model: 'archer', item: 'bow', tint: ['#c88a58', , '#c8501a'], tag: '#c8501a', words: 'laxman lakshman lakshmana लक्ष्मण', home: 'ashram' },
  hanuman: { name: 'HANUMAN', label: 'Hanuman', model: 'vanara', still: 1, tag: '#e0501a', words: 'hanuman hanumaan हनुमान बजरंगबली बजरंग पवनपुत्र', home: 'mountains', god: 1 },
  ravan: { name: 'RAVAN', label: 'Ravan', model: 'king', tint: ['#7a4a30', , '#1c1420', '#0a0808', , , , '#ff3a10'], tall: 1.14, item: 'sword', glow: .1, glowColor: '#ff3a10', tag: '#c02818', words: 'ravan ravana raavan रावण लंकेश दशानन', home: 'palace' },
  duryodhan: { name: 'DURYODHAN', label: 'Duryodhan', model: 'king', tint: ['#a86d42', , '#4a1428'], item: 'mace', tag: '#a02038', words: 'duryodhan duryodhana दुर्योधन', home: 'palace' },
  yudhishthir: { name: 'YUDHISHTHIR', label: 'Yudhishthir', model: 'king', tint: ['#c08a5a', , '#e8dcc0'], tag: '#d8b060', words: 'yudhishthir yudhishthira yudhisthir युधिष्ठिर धर्मराज', home: 'palace' },
  bhim: { name: 'BHIM', label: 'Bhim', model: 'king', tint: ['#9a5f38', , '#b8481a'], tall: 1.12, item: 'mace', tag: '#d0601a', words: 'bhim bhima bheem भीम भीमसेन', home: 'battlefield' },
  bhishma: { name: 'BHISHMA', label: 'Bhishma', model: 'king', tint: ['#b88458', , '#e8e4dc', '#e4e0d8', , , , '#8aa0c0'], item: 'bow', tag: '#c8ccd8', words: 'bhishma bheeshma भीष्म पितामह', home: 'battlefield' },
  dron: { name: 'DRONACHARYA', label: 'Dronacharya', model: 'sage', tint: ['#a8704a', , '#e8e0d0'], item: 'staff', tag: '#c8b890', words: 'dronacharya dron drona द्रोण द्रोणाचार्य परशुराम parshuram parashurama', home: 'ashram' },
  raja: { name: 'RAJA', label: 'King', model: 'king', tag: '#c89030', words: 'raja rajah maharaj maharaja king samrat राजा महाराज महाराजा सम्राट dashrath दशरथ dhritarashtra धृतराष्ट्र shalya शल्य', home: 'palace' },
  rajkumar: { name: 'RAJKUMAR', label: 'Prince', model: 'archer', tint: ['#c08850', , '#7a2a7a'], item: 'sword', tag: '#a050a0', words: 'rajkumar prince राजकुमार bharat भरत abhimanyu अभिमन्यु nakul नकुल sahdev sahadeva सहदेव ashwatthama अश्वत्थामा eklavya एकलव्य', home: 'palace' },
  rani: { name: 'RANI', label: 'Queen', model: 'woman', tag: '#d04070', words: 'rani maharani queen princess रानी महारानी राजकुमारी kaikeyi कैकेयी gandhari गांधारी', home: 'palace' },
  kunti: { name: 'KUNTI', label: 'Kunti', model: 'woman', tint: ['#b07a50', , '#e8dcc8', , , , , '#c8a060'], tag: '#d8c8a0', words: 'kunti कुंती कुन्ती yashoda यशोदा devaki देवकी', home: 'riverbank' },
  draupadi: { name: 'DRAUPADI', label: 'Draupadi', model: 'woman', tint: ['#98603c', , '#b81818', , , , , '#e0a030'], tag: '#d83030', words: 'draupadi द्रौपदी द्रोपदी पांचाली', home: 'palace' },
  sita: { name: 'SITA', label: 'Sita', model: 'woman', tint: ['#c89060', , '#e07818', , , , , '#c02848'], tag: '#e88830', words: 'sita seeta सीता जानकी radha राधा', home: 'ashram' },
  devi: { name: 'DEVI', label: 'Goddess', model: 'woman', tint: ['#d8a070', , '#c0182a', , , , , '#f0b030'], glow: .22, glowColor: '#ffb060', halo: 2, tall: 1.1, tag: '#e03050', words: 'devi durga lakshmi laxmi saraswati parvati ganga देवी दुर्गा लक्ष्मी सरस्वती पार्वती', home: 'heaven', god: 1 },
  vishnu: { name: 'VISHNU', label: 'Vishnu', model: 'vishnu', still: 1, tall: 1.2, tag: '#3a7ae0', words: 'vishnu विष्णु नारायण narayan', home: 'heaven', god: 1 },
  shiv: { name: 'SHIV', label: 'Shiv', model: 'sage', tint: ['#8a9cc0', , '#8a5a28', '#1c1614', , , , '#6a4a30'], glow: .15, glowColor: '#8ab0ff', halo: 1, tall: 1.08, tag: '#7a9ae0', words: 'shiv shiva mahadev शिव महादेव शंकर भोलेनाथ', home: 'snow', god: 1 },
  brahma: { name: 'BRAHMA', label: 'Brahma', model: 'sage', tint: ['#d8a070', , '#e8d8c0', '#f0ece4'], glow: .15, halo: 1, tag: '#e8c070', words: 'brahma ब्रह्मा brahmaji ब्रह्माजी', home: 'heaven', god: 1 },
  ganesh: { name: 'GANESH', label: 'Ganesh', model: 'ganesha', still: 1, tag: '#e0701a', words: 'ganesh ganesha ganpati गणेश गणपति', home: 'temple', god: 1 },
  rishi: { name: 'RISHI', label: 'Sage', model: 'sage', item: 'staff', tag: '#d87a20', words: 'rishi muni sadhu guru sage saint ऋषि मुनि साधु गुरु महर्षि व्यास vyas vishwamitra विश्वामित्र vashishtha वशिष्ठ narad नारद durvasa दुर्वासा chanakya चाणक्य', home: 'ashram' },
  rakshas: { name: 'RAKSHAS', label: 'Demon', model: 'giant', still: 1, tall: 1.35, tag: '#a03020', words: 'rakshas asur asura demon राक्षस असुर दैत्य दानव kumbhkaran कुंभकर्ण', home: 'storm' },
  sainik: { name: 'SAINIK', label: 'Soldier', model: 'soldier', item: 'sword', tag: '#a87a40', words: 'sainik soldier yoddha yodha warrior सैनिक योद्धा सेनापति', home: 'battlefield' },
  rohan: { name: 'ROHAN', label: 'Rohan', model: 'man', tag: '#3a7ae0', words: '', home: 'sunset' },
  maa: { name: 'MAA', label: 'Maa', model: 'woman', tint: ['#b07a50', , '#d8a020', , , , , '#8a2030'], tag: '#d8a020', words: '', home: 'sunset' },
  papa: { name: 'PAPA', label: 'Papa', model: 'man', tint: ['#a87048', , '#8a5a3a', '#5a5652'], tall: 1.05, tag: '#e07a20', words: '', home: 'sunset' },
  aman: { name: 'AMAN', label: 'Aman', model: 'man', tint: ['#b88458', , '#2f8a58'], tag: '#2f8a58', words: '', home: 'sunset' },
  dadu: { name: 'DADU', label: 'Dadu', model: 'brahmin', tint: ['#a87650', , '#efe6d2', '#e0dcd4', , , , '#8a6a4a'], item: 'staff', tag: '#8a5a3a', words: '', home: 'sunset' },
  boss: { name: 'BOSS', label: 'Boss', model: 'man', tint: ['#a87048', , '#3a3e4a', , , , , '#2a2c34'], tall: 1.06, tag: '#6a7080', words: '', home: 'city' },
  man: { name: '', label: 'Man', model: 'man', tag: '#6a9ad0', words: 'aadmi man आदमी', home: 'sunset' },
  woman: { name: '', label: 'Woman', model: 'woman', tag: '#d07090', words: 'aurat woman औरत स्त्री महिला', home: 'sunset' },
};
export const GROUPS = { pandav: { label: 'The Pandavas', of: ['yudhishthir', 'bhim', 'arjun', 'rajkumar'] }, sena: { label: 'An army', of: ['sainik', 'sainik', 'sainik', 'sainik', 'sainik', 'sainik'] }, praja: { label: 'People', of: ['man', 'woman', 'man', 'brahmin', 'woman'] }, cows: { label: 'Cows', of: [] } };
export const ITEMS = { kavach: 'Armour', kundal: 'Earrings', shakti: 'Shakti spear', vajra: 'Vajra', bow: 'Bow', sword: 'Sword', mace: 'Mace', chakra: 'Chakra', flute: 'Flute', staff: 'Staff', granth: 'Holy book', gold: 'Gold', cow: 'Cow' };
export const EPIC_ACTS = { stand: 'Stand', talk: 'Talk', walk: 'Walk in', give: 'Give', ask: 'Ask', refuse: 'Refuse', pray: 'Fold hands', bless: 'Bless', point: 'Warn', proud: 'Stand proud', think: 'Think', grieve: 'Grieve', shock: 'Be shocked', cut: 'Cut off the armour', aim: 'Aim the bow', fight: 'Fight', raise: 'Raise the hand' };
export const EPIC_WORLDS = ['riverbank', 'ashram', 'palace', 'heaven', 'battlefield', 'dream', 'forest', 'mountains', 'snow', 'ocean', 'sunset', 'desert', 'temple', 'storm', 'clouds', 'city', 'nebula'];
const HAS = { kavach: 'karna', kundal: 'karna', chakra: 'krishna', flute: 'krishna' };

const words = s => String(s).toLowerCase().match(/[\p{L}\p{M}\p{N}]+/gu) || [];
// Hindi names keep their endings apart (कर्ण ने), so a name is a whole word; nukta and the two ways to write a nasal do not matter
const norm = w => w.normalize('NFD').replace(/\u093c/g, '').replace(/ँ/g, 'ं').replace(/न्(?=[दधतथ])/g, 'ं').normalize('NFC');
const NAME = new Map(Object.entries(CAST).flatMap(([k, c]) => list(c.words).filter(Boolean).map(w => [norm(w), k])));
const nameOf = w => NAME.get(norm(w)) || null;
const table = o => Object.entries(o).map(([k, v]) => [k, list(v).map(norm)]);
const THING = table({ kavach: 'kavach kawach armour armor कवच', kundal: 'kundal earrings earring कुंडल कुण्डल', shakti: 'shakti amogh spear शक्ति अमोघ भाला भाले वासवी', vajra: 'vajra वज्र', chakra: 'chakra sudarshan चक्र सुदर्शन', bow: 'bow arrow dhanush teer baan धनुष तीर बाण गांडीव', sword: 'sword talwar तलवार', mace: 'gada mace गदा', flute: 'bansuri flute बांसुरी मुरली', granth: 'granth parv puran shastra book scripture ग्रंथ ग्रंथों पर्व पुराण पुराणों शास्त्र शास्त्रों महाभारत रामायण mahabharat mahabharata ramayan ramayana गीता', gold: 'gold sona dhan wealth सोना सोने धन स्वर्ण दौलत खजाना', cow: 'cow cows gaay gaaye गाय गायें गायों गौ' });
const LAND = table({ battlefield: 'yuddh war battle kurukshetra yudh ranbhoomi युद्ध कुरुक्षेत्र रणभूमि संग्राम रण', ashram: 'van vanvas jungle forest ashram वन वनवास जंगल आश्रम कुटिया', dream: 'sapna sapne swapna dream सपना सपने स्वप्न', palace: 'mahal palace sabha darbar court rajya hastinapur महल सभा दरबार हस्तिनापुर राजमहल सिंहासन', riverbank: 'nadi river ganga nadee नदी गंगा यमुना तट सरयू', heaven: 'swarg heaven devlok swarga स्वर्ग देवलोक इंद्रलोक', ocean: 'samudra sagar ocean sea समुद्र सागर', mountains: 'parvat pahad mountain पर्वत पहाड़', snow: 'himalaya kailash हिमालय कैलाश', temple: 'mandir temple मंदिर मन्दिर', city: 'shehar city शहर' });
const GROUP = table({ pandav: 'pandav pandavas pandava पांडव पांडवों पाण्डव पाण्डवों', sena: 'sena army kaurav kauravas सेना सेनाओं कौरव कौरवों सैनिकों', praja: 'log logon people praja लोग लोगों प्रजा जनता' });
const pick = (T, ws) => { for (let i = 0; i < ws.length; i++) for (const [k, l] of T) if (l.includes(norm(ws[i]))) return { k, i }; return null; };
const MOODS = [['gussa', /गुस्स|क्रोध|क्रुद्ध|krodh|gussa|anger|angry|rage|अपमान/i], ['darr', /डर|भय|चिंता|धोख|खतर|चेतावनी|fear|afraid|warn|dhokh|trick|deceiv/i], ['udaasi', /दुख|दुःख|(^|\s)रो(ने|ई|या|ते|ता)?(\s|$)|आंसू|आँसू|मृत्यु|मौत|(^|\s)मर|श्राप|शाप|sorrow|death|died|cried|tears|curse/i], ['khushi', /ख़?ुश|प्रसन्न|आशीर्वाद|वरदान|happy|joy|pleased|blessing|boon/i]];
// what the person does, first match wins
const DO = [['cut', /काट|उखाड़|चीर|cut off|cuts? |tore/i], ['refuse', /नहीं मान|मना कर|इनकार|इंकार|ठुकरा|अस्वीकार|nahi maan|nahin maan|refus|declin/i], ['ask', /मा[ँं]ग|भिक्षा|विनती|maang|mang|asked? for|begg?/i], ['give', /दे दी|दे दिय|दिय[ाे]|देनी|देना चा|देने|दान|(ने|उन्हें) द(ी|े)([,।\s]|$)|भेंट|सौंप|offer|gave|give|donat|daan/i], ['point', /चेतावनी|सावधान|आदेश|आज्ञा|warn|order/i], ['bless', /आशीर्वाद|वरदान|जीत चाह|bless|boon/i], ['pray', /प्रणाम|पूजा|प्रार्थना|नमस्कार|तपस्या|वंदना|pray|worship|bow(ed)? (down|to)/i], ['aim', /निशाना|(तीर|बाण)[^।]*(चला|छोड़|मार)|aimed|shot an arrow/i], ['fight', /लड़|युद्ध किया|वार किया|हमला|fought|fight|attack/i], ['grieve', /रो(ने|ए|या|ई)|शोक|मृत्यु|मौत|wept|cried|grief|died/i], ['shock', /धोख|चौंक|हैरान|dhokh|shock|deceiv|trick/i], ['think', /सोच|समझ गए|पहचान|जान(ते|कर| गए)|फ़?फ?़?ैसला|निर्णय|thought|think|knew|recogni|decision|decid/i], ['walk', /(आए|आया|आई|पहुंचे|पहुँचे|चले|गए थे|निकले|लौटे|came|arriv|went|walk)/i], ['raise', /जीत|विजय|प्रतिज्ञा|शपथ|won|victory|vow|swore/i]];
const SAID = /(कहा|बोले|बोला|बोली|समझाया|पूछा|बताया|उत्तर दिया|जवाब दिया|पुकारा|चेतावनी दी|said|asked|told|replied|warned|kaha|bole|bola|pucha|poocha)/i;
const HE = /(^|\s)(उन्होंने|उन्होने|उसने|उनका|उनकी|उनके|उन्हें|उसे|उसका|उसकी|वे|वह|वो|unhone|unhonne|usne|woh|wo|he|she|his|her)(\s|$|,)/i;

export function isEpic(text) {
  const ws = words(text), names = new Set(ws.map(nameOf).filter(k => k && !['man', 'woman', 'raja', 'rani', 'rajkumar'].includes(k)));
  return /महाभारत|रामायण|पुराण|mahabharat|ramayan/i.test(text) || names.size > 1 || (names.size && [...names].some(k => !['krishna', 'arjun', 'ram', 'laxman', 'kunti', 'sita', 'devi', 'karna', 'shiv'].includes(k)) && ws.filter(nameOf).length > 1);
}
export const epicPerson = s => words(s).map(nameOf).find(Boolean) || null;

// Every shot gets who, with, act, item, world and mood
export function directEpic(shots) {
  const count = {}, all = shots.map(s => words(s.say)); all.flat().forEach(w => { const k = nameOf(w); if (k) count[k] = (count[k] || 0) + 1; });
  const main = Object.entries(count).sort((a, b) => b[1] - a[1])[0]?.[0] || 'man';
  const guise = {}, heard = {}; let open = false, voice = null, asked = '', agent = null, partner = null, world = '', lastPair = '', lastItem = '';
  const gives = shots.map((s, i) => /कवच|kavach|armou?r/i.test(s.say) && /दे दिय|काट|gave|cut/i.test(s.say) ? i : -1).filter(i => i >= 0), bareFrom = gives.length ? gives.at(-1) : 1e9;
  shots.forEach((s, i) => {
    const ws = all[i], text = s.say, hint = words(s.hint || ''), quotes = (text.match(/["“”„]/g) || []).length;
    const start = /["“„]/.exec(text)?.index ?? -1, wasOpen = open, told = open ? '' : start >= 0 ? text.slice(0, start) : text, inside = open || quotes > 0; if (quotes % 2) open = !open;
    // people named by the narrator, with the word after each name
    const tw = words(told), seen = []; tw.forEach((w, j) => { const k = nameOf(w); if (k && !seen.some(x => x.k === k)) seen.push({ k, next: tw[j + 1] || '', j }); });
    const becomes = seen.length > 1 && /(ब्राह्मण|साधु|भिक्षुक|ऋषि|brahmin|sadhu|sage)[^।]*?(बनकर|के (भेष|वेश|रूप)|bankar|disguise)|disguised as/i.test(told) ? seen.findIndex(x => ['brahmin', 'rishi'].includes(x.k)) : -1; if (becomes >= 0) { const [d] = seen.splice(becomes, 1); guise[seen[0].k] = d.k; }
    const arrives = becomes >= 0;
    const loose = x => /^(को|का|की|के|से|में|पर|ko|ka|ki|ke|se|to|from|by|s)$/.test(x.next), act1 = seen.find(x => /^(ने|ne)$/.test(x.next)) || seen.find(x => !loose(x));
    const thing = pick(THING, hint) || pick(THING, ws), group = pick(GROUP, words(told)), place = pick(LAND, hint) || pick(LAND, words(told)) || (EPIC_WORLDS.find(w => hint.includes(w)) ? { k: EPIC_WORLDS.find(w => hint.includes(w)) } : null);
    let who = s.speaker || act1?.k || null, act = DO.find(([, r]) => r.test(told))?.[0]; const owner = thing && HAS[thing.k];
    if (inside && !s.speaker) { if (start >= 0 && !wasOpen) voice = act1?.k || (HE.test(told) ? agent : null) || voice || agent; who = voice || who; }
    const he = !who && HE.test(told); if (he) who = owner && ['cut', 'give'].includes(act) ? owner : /बदले|in return/i.test(told) && partner && act === 'ask' && agent && CAST[agent].god && !CAST[partner]?.god ? partner : agent;
    const toYou = /(^|\s)(आप|आपको|comment|कमेंट|बताइए|बताइये|subscribe|follow|you|your)(\s|$|[,.?!])/i.test(told); let other = seen.find(x => x.k !== who)?.k || null;
    if (!who && seen.length) { who = seen[0].k; other = seen[1]?.k || null; }
    const quiet = !who; if (quiet) who = group && group.k !== 'praja' ? null : main;
    // deeds between two people need the other one in the picture
    const deal = inside || s.speaker || ['give', 'ask', 'refuse', 'cut', 'walk', 'point', 'shock'].includes(act); if (!other && !toYou && !quiet && deal && who) { const p = [partner, agent, main].find(p => p && p !== who); if (p) other = p; }
    const strip = gives.includes(i) && who === 'karna';
    if (inside && who) { const known = heard[who]; if (!s.speaker || !other) other = known && known !== who ? known : who !== main ? main : Object.keys(heard).findLast(k => heard[k] === who) || partner; }
    if (arrives && who && who !== main) { other = main; act = 'walk'; }
    if (strip) other = count.indra ? 'indra' : other === 'surya' ? null : other;
    if (act === 'point' && who && !other && who !== main) other = main;
    if (toYou) { who = main; other = null; }
    if (who && other && count[other] === undefined && !s.speaker) other = null;
    if (who === 'indra' && other === 'arjun') act = 'bless';
    s.type = 'epic'; const pair = [who, other].filter(Boolean).sort().join('+');
    // the place stays until the story or the people move
    const both = [who, other], dream = both.includes('surya') && both.includes('karna'), heaven = both.includes('indra') && !both.includes('karna') && !guise.indra;
    world = place ? place.k : dream ? 'dream' : heaven ? 'heaven' : lastPair && (pair === lastPair || !other || lastPair.split('+').includes(who)) && !['dream', 'heaven', 'battlefield'].includes(world) && world ? world : both.includes('karna') ? 'riverbank' : CAST[who]?.home || world || 'palace';
    s.world = world; if (who) s.who = who; if (other) s.with = other; if (pair) lastPair = pair;
    if (who && other && (inside || act === 'point')) { heard[who] = other; }
    if (s.act === undefined && act === 'refuse' && shots[i - 1]?.group === 'cows') s.group = 'cows';
    if (group) { s.group = group.k; if (!who && group.k === 'pandav') { s.who = 'yudhishthir'; s.act = 'walk'; } }
    if (thing?.k === 'cow') { s.group = 'cows'; } else if (thing && (thing.k !== lastItem || !inside)) s.item = thing.k;
    if (['kavach', 'kundal'].includes(s.item) && /कवच|kavach|armou?r/i.test(text) && /कु[ंण]्?डल|kundal|earring/i.test(text)) { s.item = 'kavach'; s.item2 = 'kundal'; }
    if (act === 'ask' && s.item) asked = s.item; else if (act === 'give' && !s.item && asked && !/चाह|offer/i.test(told)) { s.item = asked; asked = ''; }
    // someone spoken about, who is not there: shown for a moment
    if (inside && /(ब्राह्मण|साधु|भिक्षुक|brahmin|sadhu)[^।]*(बनकर|भेष|वेश|bankar|disguise)/i.test(text)) { s.vision = 'brahmin'; delete s.item; }
    lastItem = s.item || ''; if (s.item === 'granth' && quiet && !group) { delete s.who; s.world = place ? s.world : 'temple'; }
    if (inside || s.speaker) { s.talk = true; s.act = act === 'point' ? 'point' : /मत |नहीं|never|don't|do not/i.test(text) ? 'point' : 'talk'; }
    else s.act ??= /नहीं|not/.test(told) && act === 'give' && !/दे द|दिय/.test(told) ? 'refuse' : quiet && (!act || act === 'think') ? 'proud' : act || (other ? 'talk' : quiet ? 'proud' : 'stand');
    if (s.act === 'give' && /चाह|offer|wanted/i.test(told)) s.act = 'ask', s.offer = true;
    const mood = MOODS.find(([m]) => hint.includes(m))?.[0] || MOODS.find(([, r]) => r.test(told))?.[0]; if (mood && !/बिना|without/i.test(told)) s.mood = mood;
    if (toYou) { s.act = 'stand'; delete s.mood; }
    // disguise and its end
    for (const k of [s.who, s.with]) if (guise[k] && !strip && !(inside && /एंगे|एगा|will/.test(text))) { s.guise = guise[k]; s.masked = k; }
    if (s.masked && /पहचान|असली|recogni|true form|knew/i.test(told)) { s.reveal = true; delete guise[s.masked]; } else if (s.masked && s.who === s.masked && /(ने) (दी|दिया)|gave/.test(told)) { delete s.guise; delete guise[s.masked]; delete s.masked; }
    if (i === bareFrom || (i < bareFrom && gives.includes(i))) s.strip = true; else if (i > bareFrom) s.bare = true;
    if (!inside && who) { if (agent && agent !== who) partner = agent; agent = who; if (other) partner = other; } else if (inside && other) { agent = agent || voice; partner = voice === agent ? other : partner; }
    const n = /(?:₹|\$)\s?[\d,.]*\d|\d[\d,.]*\s?(?:%|साल|दिन|वर्ष|years?|days?)/i.exec(text); if (n) s.big = n[0].trim();
    if (!inside) voice = null; delete s.hint; delete s.speaker;
  });
  return shots;
}

// the models a shot needs, so that only those are loaded
export function epicModels(s) {
  const out = new Set(), who = k => { const c = CAST[k]; if (!c) return; out.add(c.model); if (c.item) out.add(c.item); if (k === 'karna' && (s.strip || s.bare)) out.add('karnabare'); };
  who(s.who); who(s.with); if (s.guise) who(s.guise); GROUPS[s.group]?.of.forEach(who); if (s.group === 'cows' || s.item === 'cow') out.add('cow'); for (const k of [s.item, s.item2]) if (k) out.add(k); who(s.vision); if (s.strip) out.add('kavach'); return [...out].filter(Boolean);
}

// where in the line a thing is named, 0 to 1
export function namedAt(say, item) { const l = THING.find(t => t[0] === item)?.[1] || [], ws = words(say), i = ws.findIndex(w => l.includes(norm(w))); return i < 0 ? undefined : ws.slice(0, i).join('').length / (ws.join('').length || 1); }
export const filmModels = spec => new Set((spec?.shots || []).filter(s => s.type === 'epic').flatMap(epicModels));
