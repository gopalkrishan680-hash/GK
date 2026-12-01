import React from 'react';
import {Composition} from 'remotion';
import {GymVideo} from './GymVideo';
import {DURATION} from './timeline';

export const Root: React.FC = () => (
  <Composition id="GymVideo" component={GymVideo} durationInFrames={DURATION * 30} fps={30} width={1920} height={1080} />
);
