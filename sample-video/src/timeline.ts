// All times in seconds, aligned to the voiceover (word timings from Whisper + pause detection).

export type Layout = 'full' | 'card' | 'red' | 'end';

export type Shot = {
  img: string; // panel file in public/hd
  start: number;
  end: number;
  layout: Layout;
  big?: string; // big number for 'card'
  sub?: string; // label under the big number
  chapter?: string; // small step tag in the corner
  sfx?: 'whoosh' | 'boom' | 'click' | 'riser';
  glitch?: boolean;
};

export type Caption = {
  text: string;
  start: number;
  end: number;
  hl?: string[]; // words to highlight
  gold?: boolean;
  size?: 'big';
};

export const DURATION = 88;

export const shots: Shot[] = [
  {img: 'p01', start: 0, end: 1.0, layout: 'full', sfx: 'boom'},
  {img: 'p02', start: 1.0, end: 4.26, layout: 'full', sfx: 'whoosh'},
  {img: 'p03', start: 4.26, end: 6.26, layout: 'full'},
  {img: 'p04', start: 6.26, end: 8.34, layout: 'full'},
  {img: 'p05', start: 8.34, end: 10.36, layout: 'full'},
  {img: 'p06', start: 10.36, end: 11.18, layout: 'red', sfx: 'whoosh'},
  {img: 'p07', start: 11.18, end: 14.06, layout: 'full'},
  {img: 'p08', start: 14.06, end: 15.5, layout: 'full', sfx: 'boom'},
  {img: 'p09', start: 15.5, end: 17.34, layout: 'full', sfx: 'whoosh'},
  {img: 'p10', start: 17.34, end: 19.52, layout: 'full'},
  {img: 'p11', start: 19.52, end: 21.98, layout: 'full'},
  {img: 'p12', start: 21.98, end: 25.26, layout: 'full', sfx: 'whoosh'},
  {img: 'p14', start: 25.26, end: 26.84, layout: 'full'},
  {img: 'p13', start: 26.84, end: 28.52, layout: 'card', big: '6–8', sub: 'हफ्ते बाद', sfx: 'click'},
  {img: 'p15', start: 28.52, end: 30.04, layout: 'full', sfx: 'whoosh'},
  {img: 'p16', start: 30.04, end: 31.84, layout: 'card', big: '8–12', sub: 'हफ्ते', sfx: 'click'},
  {img: 'p16', start: 31.84, end: 33.76, layout: 'card', big: '3', sub: 'पूरे महीने', sfx: 'boom'},
  {img: 'p17', start: 33.76, end: 35.76, layout: 'full', sfx: 'whoosh'},
  {img: 'p18', start: 35.76, end: 37.18, layout: 'full'},
  {img: 'p19', start: 37.18, end: 40.12, layout: 'red', sfx: 'boom'},
  {img: 'p20', start: 40.12, end: 42.56, layout: 'full', sfx: 'whoosh'},
  {img: 'p21', start: 42.56, end: 45.98, layout: 'card', big: '½–1', sub: 'किलो मसल / महीना', sfx: 'click'},
  {img: 'p22', start: 45.98, end: 48.3, layout: 'full', sfx: 'whoosh'},
  {img: 'p23', start: 48.3, end: 51.76, layout: 'full'},
  {img: 'p24', start: 51.76, end: 56.36, layout: 'full', sfx: 'whoosh'},
  {img: 'p25', start: 56.36, end: 58.84, layout: 'red', sfx: 'boom'},
  {img: 'p26', start: 58.84, end: 61.72, layout: 'full', chapter: '01 · प्रोग्रेस', sfx: 'whoosh'},
  {img: 'p27', start: 61.72, end: 66.52, layout: 'card', big: '1.6 ग्राम', sub: 'प्रोटीन × हर किलो वज़न', chapter: '02 · प्रोटीन', sfx: 'click'},
  {img: 'p28', start: 66.52, end: 69.54, layout: 'card', big: '110 ग्राम', sub: '70 किलो के लिए', sfx: 'click'},
  {img: 'p29', start: 69.54, end: 71.47, layout: 'card', big: '7–9', sub: 'घंटे नींद', chapter: '03 · नींद', sfx: 'click'},
  {img: 'p30', start: 71.47, end: 75.27, layout: 'full', sfx: 'whoosh'},
  {img: 'p31', start: 75.27, end: 77.4, layout: 'full', sfx: 'whoosh'},
  {img: 'p32', start: 77.4, end: 78.4, layout: 'full'},
  {img: 'p33', start: 78.4, end: 80.37, layout: 'full'},
  {img: 'p34', start: 80.37, end: 83.03, layout: 'full', sfx: 'whoosh'},
  {img: 'p35', start: 83.03, end: 84.7, layout: 'full', glitch: true, sfx: 'riser'},
  {img: 'p36', start: 84.7, end: DURATION, layout: 'end', sfx: 'boom'},
];

export const captions: Caption[] = [
  {text: 'रुको!', start: 0.0, end: 0.95, size: 'big'},
  {text: 'अगर तुम जिम जा रहे हो', start: 1.0, end: 2.22},
  {text: 'और शीशे में कुछ नहीं बदल रहा', start: 2.26, end: 3.95, hl: ['कुछ', 'नहीं']},
  {text: 'तो ये वीडियो तुम्हारे लिए है।', start: 4.26, end: 5.75},
  {text: 'गलती तुम्हारी बॉडी की नहीं है', start: 6.26, end: 8.05, hl: ['नहीं']},
  {text: 'तुम्हारी उम्मीदें गलत हैं।', start: 8.34, end: 9.8, hl: ['उम्मीदें']},
  {text: 'सच बताऊं?', start: 10.36, end: 11.1, size: 'big'},
  {text: 'जिम के पहले एक महीने में', start: 11.18, end: 12.75},
  {text: 'जो स्ट्रेंथ बढ़ती है', start: 12.78, end: 13.8, hl: ['स्ट्रेंथ']},
  {text: 'वो मसल है ही नहीं!', start: 14.06, end: 15.3, hl: ['नहीं!']},
  {text: 'वो तुम्हारा दिमाग है।', start: 15.5, end: 16.9, hl: ['दिमाग']},
  {text: 'तुम्हारा नर्वस सिस्टम सीख रहा होता है', start: 17.34, end: 19.45, hl: ['नर्वस', 'सिस्टम']},
  {text: 'कि मसल्स को कैसे इस्तेमाल करना है।', start: 19.52, end: 21.5},
  {text: 'पहले दिमाग जिम जाता है,', start: 21.98, end: 23.7, hl: ['दिमाग']},
  {text: 'मसल बाद में।', start: 23.94, end: 25.0, hl: ['बाद']},
  {text: 'असली मसल बनना शुरू होती है', start: 25.26, end: 26.8},
  {text: 'और शीशे में साफ़ फर्क?', start: 28.52, end: 30.0, hl: ['फर्क?']},
  {text: 'और ज़्यादातर लोग', start: 33.76, end: 34.62},
  {text: 'ठीक इसी से पहले जिम छोड़ देते हैं।', start: 34.66, end: 36.9, hl: ['छोड़']},
  {text: 'अब एक ऐसा नंबर सुनो', start: 37.18, end: 38.52},
  {text: 'जो कोई नहीं बताता।', start: 38.56, end: 39.8, hl: ['कोई', 'नहीं']},
  {text: 'एक बिगिनर लड़का पूरी मेहनत करके भी', start: 40.12, end: 42.45},
  {text: 'लड़कियों में ये लगभग आधा', start: 45.98, end: 48.0, hl: ['आधा']},
  {text: 'दूसरे साल में ये रफ़्तार और आधी', start: 48.3, end: 51.4, hl: ['आधी']},
  {text: 'मतलब तुम्हारा पहला साल', start: 51.76, end: 53.1, hl: ['पहला']},
  {text: 'सोने जैसा कीमती है।', start: 53.14, end: 54.5, hl: ['सोने', 'कीमती'], gold: true},
  {text: 'उसे बर्बाद मत करो।', start: 54.72, end: 56.0, hl: ['बर्बाद']},
  {text: 'तो करना क्या है?', start: 56.36, end: 57.3, size: 'big'},
  {text: 'सिर्फ़ तीन चीज़ें।', start: 57.48, end: 58.6, size: 'big', hl: ['तीन']},
  {text: 'हर हफ्ते थोड़ा वज़न या थोड़े रेप्स बढ़ाओ', start: 58.84, end: 61.3, hl: ['बढ़ाओ']},
  {text: 'मसल जिम में टूटती है,', start: 71.47, end: 73.0, hl: ['टूटती']},
  {text: 'और नींद में बनती है।', start: 73.05, end: 74.8, hl: ['बनती'], gold: true},
  {text: '3 महीने रुको, फर्क दिखेगा।', start: 75.27, end: 77.0, hl: ['फर्क']},
  {text: '1 साल रुको,', start: 77.4, end: 78.35},
  {text: 'लोग पूछेंगे क्या खाते हो।', start: 78.4, end: 80.1, hl: ['क्या', 'खाते']},
  {text: 'और अगर अभी भी लग रहा है', start: 80.37, end: 81.6},
  {text: 'कि कुछ नहीं बदल रहा,', start: 81.62, end: 82.9},
  {text: 'तो ये वीडियो फिर से देखो।', start: 83.03, end: 84.6, hl: ['फिर', 'से']},
];
