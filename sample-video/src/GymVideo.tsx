import React from 'react';
import {
  AbsoluteFill, Audio, Img, Sequence, interpolate, spring, staticFile,
  useCurrentFrame, useVideoConfig, random,
} from 'remotion';
import {shots, captions, Shot, Caption} from './timeline';

const C = {
  red: '#b3121f', deepRed: '#5e0710', cream: '#efe6d6', ink: '#141414',
  gold: '#f2c14e', white: '#ffffff',
};

const fontCss = `
@font-face{font-family:'Tiro';src:url(${staticFile('fonts/tiro-deva.woff2')}) format('woff2');unicode-range:U+0900-097F,U+1CD0-1CF9,U+200C-200D,U+20A8,U+20B9,U+25CC,U+A830-A839,U+A8E0-A8FF;}
@font-face{font-family:'Tiro';src:url(${staticFile('fonts/tiro-latin.woff2')}) format('woff2');unicode-range:U+0000-00FF,U+2013,U+2014,U+00BD,U+00D7;}
@font-face{font-family:'NotoBold';font-weight:800;src:url(${staticFile('fonts/noto-deva-800.woff2')}) format('woff2');unicode-range:U+0900-097F,U+1CD0-1CF9,U+200C-200D,U+20A8,U+20B9,U+25CC,U+A830-A839,U+A8E0-A8FF;}
@font-face{font-family:'NotoBold';font-weight:800;src:url(${staticFile('fonts/noto-latin-800.woff2')}) format('woff2');unicode-range:U+0000-00FF,U+2013,U+2014,U+00BD,U+00D7;}
`;

// ---------- image layers ----------
const KenBurns: React.FC<{shot: Shot; idx: number; dur: number}> = ({shot, idx, dur}) => {
  const f = useCurrentFrame();
  const dir = idx % 2 === 0 ? 1 : -1;
  const scale = interpolate(f, [0, dur], [1.08, 1.2]);
  const x = interpolate(f, [0, dur], [0, dir * 30]);
  // little punch-in at the cut
  const punch = interpolate(f, [0, 5], [1.04, 1], {extrapolateRight: 'clamp'});
  return (
    <AbsoluteFill style={{overflow: 'hidden', background: '#000'}}>
      <Img src={staticFile(`hd/${shot.img}.jpg`)} style={{
        width: '100%', height: '100%', objectFit: 'cover', objectPosition: '50% 45%',
        transform: `scale(${scale * punch}) translateX(${x}px)`,
        filter: 'contrast(1.08) saturate(0.9)',
      }} />
      <AbsoluteFill style={{background: 'radial-gradient(ellipse at center, rgba(0,0,0,0) 45%, rgba(0,0,0,0.75) 100%)'}} />
      <AbsoluteFill style={{background: 'linear-gradient(to bottom, rgba(0,0,0,0) 55%, rgba(0,0,0,0.65) 100%)'}} />
    </AbsoluteFill>
  );
};

const Framed: React.FC<{shot: Shot; dur: number; size: number; style?: React.CSSProperties}> = ({shot, dur, size, style}) => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const s = spring({frame: f, fps, config: {damping: 14, stiffness: 120}});
  const zoom = interpolate(f, [0, dur], [1.0, 1.1]);
  return (
    <div style={{
      width: size, height: size, borderRadius: 28, overflow: 'hidden',
      boxShadow: '0 30px 80px rgba(0,0,0,0.45)', transform: `scale(${0.85 + 0.15 * s}) rotate(${(1 - s) * -3}deg)`,
      opacity: s, ...style,
    }}>
      <Img src={staticFile(`hd/${shot.img}.jpg`)} style={{width: '100%', height: '100%', objectFit: 'cover', transform: `scale(${zoom})`}} />
    </div>
  );
};

const CardLayout: React.FC<{shot: Shot; dur: number}> = ({shot, dur}) => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const pop = spring({frame: f - 3, fps, config: {damping: 11, stiffness: 160}});
  const sub = spring({frame: f - 10, fps, config: {damping: 16}});
  return (
    <AbsoluteFill style={{background: C.cream, flexDirection: 'row', alignItems: 'center', padding: '0 120px', gap: 80}}>
      <div style={{flex: 1, display: 'flex', flexDirection: 'column', justifyContent: 'center'}}>
        <div style={{
          fontFamily: 'NotoBold', fontWeight: 800, fontSize: shot.big!.length > 5 ? 170 : 250, lineHeight: 1.05,
          color: C.red, transform: `scale(${0.6 + 0.4 * pop})`, transformOrigin: 'left center', opacity: pop,
          textShadow: '6px 8px 0 rgba(0,0,0,0.08)', whiteSpace: 'nowrap',
        }}>{shot.big}</div>
        <div style={{
          fontFamily: 'Tiro', fontStyle: 'italic', fontSize: 78, color: C.ink, marginTop: 10,
          opacity: sub, transform: `translateY(${(1 - sub) * 30}px)`,
        }}>{shot.sub}</div>
        <div style={{width: interpolate(sub, [0, 1], [0, 220]), height: 8, background: C.ink, marginTop: 34}} />
      </div>
      <Framed shot={shot} dur={dur} size={760} />
    </AbsoluteFill>
  );
};

const RedLayout: React.FC<{shot: Shot; dur: number}> = ({shot, dur}) => (
  <AbsoluteFill style={{background: `radial-gradient(circle at 30% 50%, ${C.red} 0%, ${C.deepRed} 80%)`, justifyContent: 'center', alignItems: 'flex-start', paddingLeft: 150}}>
    <Framed shot={shot} dur={dur} size={800} />
  </AbsoluteFill>
);

const EndLayout: React.FC<{shot: Shot; dur: number}> = ({shot, dur}) => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const s = spring({frame: f - 12, fps, config: {damping: 14}});
  return (
    <AbsoluteFill style={{background: `radial-gradient(circle at 50% 45%, ${C.red} 0%, ${C.deepRed} 85%)`, justifyContent: 'center', alignItems: 'center'}}>
      <Framed shot={shot} dur={dur} size={620} style={{borderRadius: '50%'}} />
      <div style={{fontFamily: 'NotoBold', fontWeight: 800, fontSize: 84, color: C.white, marginTop: 40, opacity: s, transform: `translateY(${(1 - s) * 40}px)`}}>
        सब्सक्राइब करो
      </div>
    </AbsoluteFill>
  );
};

const Chapter: React.FC<{text: string; dark: boolean}> = ({text, dark}) => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const s = spring({frame: f - 4, fps, config: {damping: 15}});
  return (
    <div style={{
      position: 'absolute', top: 70, left: 120, padding: '14px 30px', background: dark ? C.red : C.ink,
      color: C.white, fontFamily: 'NotoBold', fontWeight: 800, fontSize: 44, borderRadius: 6,
      transform: `translateX(${(1 - s) * -60}px)`, opacity: s,
    }}>{text}</div>
  );
};

const Glitch: React.FC = () => {
  const f = useCurrentFrame();
  const bars = Array.from({length: 7}).map((_, i) => {
    const y = random(`y${i}-${Math.floor(f / 2)}`) * 100;
    const h = 1 + random(`h${i}-${Math.floor(f / 2)}`) * 5;
    return <div key={i} style={{position: 'absolute', left: 0, right: 0, top: `${y}%`, height: `${h}%`, background: 'rgba(255,255,255,0.10)', mixBlendMode: 'screen'}} />;
  });
  return <AbsoluteFill style={{pointerEvents: 'none'}}>{bars}</AbsoluteFill>;
};

const ShotView: React.FC<{shot: Shot; idx: number; dur: number}> = ({shot, idx, dur}) => {
  const dark = shot.layout !== 'card';
  return (
    <AbsoluteFill>
      {shot.layout === 'full' && <KenBurns shot={shot} idx={idx} dur={dur} />}
      {shot.layout === 'card' && <CardLayout shot={shot} dur={dur} />}
      {shot.layout === 'red' && <RedLayout shot={shot} dur={dur} />}
      {shot.layout === 'end' && <EndLayout shot={shot} dur={dur} />}
      {shot.glitch && <Glitch />}
      {shot.chapter && <Chapter text={shot.chapter} dark={dark} />}
    </AbsoluteFill>
  );
};

// ---------- captions ----------
const shotAt = (t: number) => shots.find((s) => t >= s.start && t < s.end) ?? shots[0];

const CaptionView: React.FC<{cap: Caption; dur: number}> = ({cap, dur}) => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const words = cap.text.split(' ');
  const shot = shotAt(cap.start + 0.01);
  const onRed = shot.layout === 'red';
  const big = cap.size === 'big';
  const span = Math.max(1, dur * 0.7);
  const out = interpolate(f, [dur - 3, dur], [1, 0], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp'});

  const box: React.CSSProperties = onRed
    ? {position: 'absolute', left: 1020, right: 100, top: 0, bottom: 0, display: 'flex', alignItems: 'center'}
    : big
      ? {position: 'absolute', inset: 0, display: 'flex', alignItems: 'center', justifyContent: 'center'}
      : {position: 'absolute', left: 140, right: 140, bottom: 90, display: 'flex', justifyContent: 'center'};

  return (
    <div style={{...box, opacity: out}}>
      <div style={{
        display: 'flex', flexWrap: 'wrap', justifyContent: onRed ? 'flex-start' : 'center', columnGap: big || onRed ? 28 : 18,
        fontFamily: big || onRed ? 'NotoBold' : 'Tiro', fontWeight: big || onRed ? 800 : 400,
        fontSize: onRed ? (big ? 120 : 92) : big ? 190 : 72, lineHeight: 1.35,
      }}>
        {words.map((w, i) => {
          const at = Math.round((i / words.length) * span);
          const s = spring({frame: f - at, fps, config: {damping: 13, stiffness: 200}});
          const isHl = cap.hl?.includes(w);
          const color = isHl ? (cap.gold || onRed ? C.gold : '#ff3b3b') : C.white;
          return (
            <span key={i} style={{
              color, opacity: s, display: 'inline-block',
              transform: `translateY(${(1 - s) * 24}px) scale(${0.9 + 0.1 * s})`,
              fontStyle: !big && !onRed && isHl ? 'italic' : 'normal',
              textShadow: onRed ? 'none' : '0 4px 18px rgba(0,0,0,0.9), 0 2px 4px rgba(0,0,0,0.8)',
            }}>{w}</span>
          );
        })}
      </div>
    </div>
  );
};

// ---------- film grain + flash ----------
const Grain: React.FC = () => {
  const f = useCurrentFrame();
  const x = Math.floor(random(`gx${f}`) * 200);
  const y = Math.floor(random(`gy${f}`) * 200);
  return (
    <AbsoluteFill style={{
      backgroundImage: `url(${staticFile('grain.png')})`, backgroundPosition: `${x}px ${y}px`,
      opacity: 0.09, mixBlendMode: 'overlay', pointerEvents: 'none',
    }} />
  );
};

const Flash: React.FC = () => {
  const f = useCurrentFrame();
  return <AbsoluteFill style={{background: '#fff', opacity: interpolate(f, [0, 4], [0.55, 0], {extrapolateRight: 'clamp'})}} />;
};

export const GymVideo: React.FC = () => {
  const {fps} = useVideoConfig();
  const fr = (t: number) => Math.round(t * fps);
  return (
    <AbsoluteFill style={{background: '#000'}}>
      <style>{fontCss}</style>
      {shots.map((s, i) => (
        <Sequence key={`s${i}`} from={fr(s.start)} durationInFrames={fr(s.end) - fr(s.start)}>
          <ShotView shot={s} idx={i} dur={fr(s.end) - fr(s.start)} />
        </Sequence>
      ))}
      {captions.map((c, i) => (
        <Sequence key={`c${i}`} from={fr(c.start)} durationInFrames={fr(c.end) - fr(c.start)}>
          <CaptionView cap={c} dur={fr(c.end) - fr(c.start)} />
        </Sequence>
      ))}
      {shots.filter((s) => s.sfx === 'boom').map((s, i) => (
        <Sequence key={`f${i}`} from={fr(s.start)} durationInFrames={5}><Flash /></Sequence>
      ))}
      <Grain />
      <Audio src={staticFile('voice.wav')} />
      <Audio src={staticFile('sfx/music.wav')} volume={0.16} />
      {shots.filter((s) => s.sfx).map((s, i) => (
        <Sequence key={`a${i}`} from={Math.max(0, fr(s.start) - (s.sfx === 'whoosh' ? 6 : s.sfx === 'riser' ? 20 : 0))}>
          <Audio src={staticFile(`sfx/${s.sfx}.wav`)} volume={s.sfx === 'boom' ? 0.55 : s.sfx === 'click' ? 0.5 : 0.35} />
        </Sequence>
      ))}
    </AbsoluteFill>
  );
};
