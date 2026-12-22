/* Rekha Studio — ready-made scenes and starter videos. Positions are 0..1 of the frame; widths are a share of the frame width. */
'use strict';
const TEMPLATES = (() => {
  const T = (s, o = {}) => ({ type: 'text', text: { s, ...o.t }, x: o.x ?? .5, y: o.y ?? .5, w: o.w ?? .7, dur: o.dur, ex: o.ex });
  const I = (ref, x, y, w, o = {}) => ({ type: 'prop', ref, x, y, w, ...o });
  const H = (preset, pose, x, y, w, o = {}) => ({ type: 'char', preset, pose, x, y, w, ...o });
  const SCENES = [
    { id: 'title', n: 'Title', items: [T('Your big title', { y: .42, w: .8, t: { size: 150, font: 'Permanent Marker' } }), I('underline', .5, .6, .5), I('sparkle', .84, .3, .09)] },
    { id: 'explain', n: 'Person explains', items: [H(0, 'present', .26, .55, 0.25), I('bubble', .64, .38, .42), T('Here is the *simple* idea', { x: .64, y: .36, w: .34, t: { size: 64 } }), T('Explain it in one line', { x: .64, y: .8, w: .5, t: { size: 58, weight: 400 } })] },
    { id: 'three', n: 'Three points', items: [T('3 things to know', { y: .14, t: { size: 92 } }), I('bulb', .2, .45, .14), I('target', .5, .45, .15), I('rocket', .8, .45, .13), T('Idea', { x: .2, y: .74, w: .26, t: { size: 64 } }), T('Goal', { x: .5, y: .74, w: .26, t: { size: 64 } }), T('Growth', { x: .8, y: .74, w: .26, t: { size: 64 } })] },
    { id: 'problem', n: 'Problem → solution', items: [H(2, 'sad', .18, .56, 0.22, { face: 'sad' }), T('Problem', { x: .18, y: .14, w: .3, t: { size: 70, color: '#e8504a' } }), I('arrow-right', .5, .5, .2), H(3, 'celebrate', .82, .56, 0.23, { face: 'big-smile' }), T('Solution', { x: .82, y: .14, w: .3, t: { size: 70, color: '#3a9d4a' } })] },
    { id: 'number', n: 'Big number', items: [T('*85%*', { y: .4, w: .6, t: { size: 230, font: 'Bangers' } }), T('of people agree', { y: .7, w: .7, t: { size: 80 } }), I('chart-up', .84, .4, .16)] },
    { id: 'versus', n: 'Compare (VS)', items: [I('house', .25, .42, .2), I('vs', .5, .45, .1), I('building', .75, .42, .16), T('Old way', { x: .25, y: .8, w: .35, t: { size: 70 } }), T('New way', { x: .75, y: .8, w: .35, t: { size: 70 } })] },
    { id: 'timeline', n: 'Timeline', items: [I('arrow-long', .5, .55, .9, { lineScale: .5 }), I('flag', .14, .36, .07), I('calendar', .38, .36, .08), I('gears', .62, .36, .09), I('trophy', .86, .36, .08), T('2020', { x: .14, y: .7, w: .2, t: { size: 56 } }), T('2022', { x: .38, y: .7, w: .2, t: { size: 56 } }), T('2024', { x: .62, y: .7, w: .2, t: { size: 56 } }), T('2026', { x: .86, y: .7, w: .2, t: { size: 56 } })] },
    { id: 'idea', n: 'Big idea', items: [H(4, 'think', .3, .56, 0.23, { face: 'thinking' }), I('thought', .62, .3, .26), I('bulb', .62, .28, .08), T('What if…?', { x: .7, y: .7, w: .4, t: { size: 90 } })] },
    { id: 'checklist', n: 'Checklist', items: [I('clipboard', .22, .5, .22), T('✓ Plan it', { x: .62, y: .3, w: .5, t: { size: 76, align: 'left' } }), T('✓ Do it', { x: .62, y: .5, w: .5, t: { size: 76, align: 'left' } }), T('✓ *Share it*', { x: .62, y: .7, w: .5, t: { size: 76, align: 'left' } })] },
    { id: 'quote', n: 'Quote', items: [T('“Small steps every day make *big* change.”', { y: .4, w: .74, t: { size: 84, font: 'Caveat' } }), T('— Someone wise', { x: .62, y: .72, w: .5, t: { size: 56, weight: 400 } }), H(10, 'stand', .12, .62, 0.17)] },
    { id: 'money', n: 'Money growth', items: [I('coins', .2, .6, .18), I('chart-up', .5, .45, .22), I('money-bag', .8, .58, .16), T('Save → Invest → *Grow*', { y: .88, w: .8, t: { size: 72 } })] },
    { id: 'thanks', n: 'Thank you / subscribe', items: [T('Thank you!', { y: .3, w: .8, t: { size: 150, font: 'Pacifico', weight: 400 } }), I('thumbs-up', .3, .65, .12), I('bell', .5, .65, .11), I('heart', .7, .65, .11), T('Like • Subscribe • Share', { y: .88, w: .8, t: { size: 56 } })] },
    { id: 'hindi', n: 'Hindi title', items: [T('आज की *कहानी*', { y: .4, w: .8, t: { size: 140, font: 'Yatra One', weight: 400 } }), I('book', .5, .72, .14)] },
    { id: 'empty', n: 'Empty scene', items: [] },
  ];
  // starter videos = lists of scene template ids with replacement texts
  const VIDEOS = [
    { id: 'explainer', n: 'Explainer starter', board: 'white', scenes: [['title', ['How to save money']], ['problem'], ['three', ['3 simple steps', 'Plan', 'Save', 'Grow']], ['money'], ['thanks']] },
    { id: 'chalk', n: 'Classroom (blackboard)', board: 'black', scenes: [['title', ['Today’s lesson']], ['idea'], ['checklist'], ['thanks']] },
    { id: 'glass', n: 'Tech pitch (glassboard)', board: 'glass', scenes: [['title', ['Meet our app']], ['number', ['*10x*', 'faster than before']], ['versus'], ['timeline'], ['thanks']] },
    { id: 'hindi', n: 'Hindi kahani', board: 'paper', scenes: [['hindi'], ['explain', [null, 'एक *आसान* सी बात', 'हर दिन थोड़ा सीखो']], ['problem', [null, 'मुश्किल', null, 'हल']], ['thanks', ['धन्यवाद!', 'Like • Subscribe • Share']]] },
  ];
  function build(tpl, P, texts) {
    const [DW, DH] = ENGINE.dims(P), portrait = DH > DW, items = []; let ti = 0;
    for (const s of tpl.items) {
      let x = s.x * DW, y = s.y * DH, w = s.w * DW;
      if (portrait && !s.abs) { w = s.w * DW * 1.55; y = 0.18 * DH + s.y * DH * 0.64; }
      let it;
      if (s.type === 'text') {
        const t = { ...s.text }; if (texts && texts[ti] != null) t.s = texts[ti]; ti++;
        it = ENGINE.newItem('text', { x, y, w: Math.max(w, 200) }); Object.assign(it.text, t);
        if (portrait && !s.abs) it.text.size = Math.round(it.text.size * 0.9);
        it.enter.dur = clamp(0.4 + t.s.length * 0.07, 0.8, 4);
      } else if (s.type === 'char') {
        const pr = PEOPLE.PRESETS[s.preset % PEOPLE.PRESETS.length][1];
        it = ENGINE.newItem('char', { x, y, w }); it.char = { ...pr, pose: s.pose || 'stand', face: s.face || 'smile' };
      } else {
        it = ENGINE.newItem('prop', { ref: s.ref, x, y, w }); if (s.lineScale) it.lineScale = s.lineScale;
        it.enter.dur = 1.6;
      }
      items.push(it);
    }
    return items;
  }
  function sceneFrom(id, P, texts) { const tpl = SCENES.find(s => s.id === id) || SCENES[SCENES.length - 1]; const sc = ENGINE.newScene(tpl.n); sc.items = build(tpl, P, texts); sc.subtitle = ''; return sc; }
  function videoFrom(id, aspect) {
    const v = VIDEOS.find(x => x.id === id) || VIDEOS[0], P = ENGINE.newProject(v.n);
    P.settings.aspect = aspect || '16:9'; P.settings.board = v.board;
    if (v.board === 'glass') P.settings.colorMode = 'with';
    P.scenes = v.scenes.map(([sid, texts], i) => { const sc = sceneFrom(sid, P, texts); sc.name = 'Scene ' + (i + 1); return sc; });
    if (v.id === 'glass') P.scenes.forEach(s => s.camera.mode = 'follow');
    return P;
  }
  return { SCENES, VIDEOS, sceneFrom, videoFrom, build };
})();
