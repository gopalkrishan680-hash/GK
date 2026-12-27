// Ready-made storyboards. Edit them in the app as cards, or as code.
const S = 'Sizes: 1 yojana taken as 13 km';
export const films = [
{ id: 'gods', name: 'Size of Hindu gods', format: '16:9', spec: { title: 'How big are Hindu gods?', music: 'epic', shots: [
  { type: 'title', world: 'sunset', model: 'fish', title: 'How big are Hindu gods?', subtitle: 'From 6 feet to infinity', say: 'How big are the gods and giants of Hindu scripture? Let us measure them, one by one.' },
  { type: 'giant', model: 'human', world: 'mountains', name: 'Human', about: 'our measuring stick', size: '6 feet', say: 'We begin with a human being. Six feet tall.' },
  { type: 'giant', model: 'giant', world: 'city', name: 'Kumbhakarna', about: 'the sleeping brother of Ravana', size: '1.1 km', source: 'Ramayana, Yuddha Kanda: 600 bows tall', compare: 'taller than the Burj Khalifa', say: 'Kumbhakarna, the sleeping giant. Six hundred bows tall. More than a kilometer. He would look down on the tallest building on Earth.' },
  { type: 'giant', model: 'vanara', world: 'orbit', name: 'Hanuman', about: "Rama's messenger", size: '90 yojanas', source: 'Ramayana, Sundara Kanda. ' + S, compare: 'his head is far above the space station', say: 'Hanuman, crossing the ocean to Lanka, grew to ninety yojanas. Over a thousand kilometers. His head would rise far above the space station.' },
  { type: 'giant', model: 'goldmountain', world: 'clouds', name: 'Mount Mandara', about: 'the churning rod of the gods', size: '11,000 yojanas', source: 'Mahabharata, Adi Parva. ' + S, compare: '11 Earths would fit along it', say: 'To churn the ocean, the gods pulled up a mountain. Mandara. Eleven thousand yojanas high.' },
  { type: 'giant', model: 'demonhead', world: 'nebula', name: 'Rahu', about: 'the shadow behind the eclipses', size: '13,000 yojanas', source: 'Bhagavata Purana 5.24. ' + S, say: 'Rahu, the shadow who swallows the Sun and the Moon. Thirteen thousand yojanas wide.' },
  { type: 'giant', model: 'turtle', world: 'underwater', name: 'Kurma', about: 'the tortoise avatar of Vishnu', size: '100,000 yojanas', source: 'Bhagavata Purana 8.7. ' + S, compare: 'about the width of the Sun', say: 'Kurma, the tortoise, carried that mountain on a back one hundred thousand yojanas wide. Almost the size of the Sun.' },
  { type: 'giant', model: 'fish', world: 'space', name: 'Matsya', about: 'the fish avatar of Vishnu', size: '1 million yojanas', source: 'Bhagavata Purana 8.24. ' + S, compare: 'light needs 43 seconds to cross him', say: 'And Matsya, the golden fish. One million yojanas long. Even light needs forty three seconds to travel from his tail to his horn.' },
  { type: 'lineup', world: 'nebula', title: 'Side by side', say: 'Every one of them, side by side.' },
  { type: 'giant', model: 'pillar', world: 'nebula', name: 'Shiva', about: 'the pillar of light without an end', size: 'infinite', source: 'Shiva Purana', beside: false, say: 'But one form could never be measured. Shiva, as a pillar of light. Brahma flew up. Vishnu dug down. Neither ever found an end.' },
  { type: 'ending', model: 'pillar', world: 'nebula', title: 'Har Har Mahadev' } ] } },
{ id: 'universe', name: 'Size of the universe', format: '16:9', spec: { title: 'How big is the universe?', music: 'space', shots: [
  { type: 'title', world: 'nebula', model: 'galaxy', title: 'How big is the universe?', subtitle: 'From you to the Milky Way' },
  { type: 'giant', model: 'human', world: 'sunset', name: 'You', about: 'about 1.7 meters', size: '1.7 m', say: 'This is you.' },
  { type: 'giant', model: 'moon', world: 'space', name: 'The Moon', about: 'our nearest neighbour', size: '3,474 km', beside: false, say: 'The Moon. Three thousand four hundred kilometers across.' },
  { type: 'giant', model: 'earth', world: 'space', name: 'Earth', about: 'home', size: '12,742 km', say: 'Earth is nearly four times wider.' },
  { type: 'giant', model: 'jupiter', world: 'space', name: 'Jupiter', about: 'the giant planet', size: '139,820 km', compare: '11 Earths side by side', say: 'Jupiter. Eleven Earths would fit across it.' },
  { type: 'giant', model: 'sun', world: 'space', name: 'The Sun', about: 'an ordinary star', size: '1.391 million km', compare: '109 Earths side by side', say: 'The Sun is ten times wider again.' },
  { type: 'giant', model: 'redgiant', world: 'nebula', name: 'Betelgeuse', about: 'a red supergiant', size: '1.06 billion km', compare: 'it would swallow Mars', say: 'But next to Betelgeuse, our Sun is only a dot.' },
  { type: 'giant', model: 'galaxy', world: 'space', name: 'The Milky Way', about: 'our galaxy', size: '100,000 light years', say: 'And all of it is a speck inside the Milky Way. One hundred thousand light years from edge to edge.' },
  { type: 'ending', world: 'sunset', model: 'galaxy', title: 'And you are here', subtitle: 'looking up' } ] } },
{ id: 'beasts', name: 'Biggest animals', format: '9:16', spec: { title: 'Biggest animals ever', music: 'tension', shots: [
  { type: 'title', world: 'desert', model: 'trex', title: 'Biggest animals ever', subtitle: 'Who was the largest?' },
  { type: 'giant', model: 'human', world: 'desert', name: 'Human', about: 'average adult', size: '1.7 m', say: 'A human. One point seven meters.' },
  { type: 'giant', model: 'elephant', world: 'desert', name: 'African elephant', about: 'largest land animal today', size: '7 m', say: 'The African elephant. Up to seven meters long.' },
  { type: 'giant', model: 'trex', world: 'forest', name: 'T. rex', about: 'king of the dinosaurs', size: '12 m', compare: 'as long as a city bus', say: 'Tyrannosaurus rex. Twelve meters, from its teeth to the tip of its tail.' },
  { type: 'giant', model: 'whale', world: 'underwater', name: 'Blue whale', about: 'the largest animal ever known', size: '30 m', compare: 'its heart weighs as much as a motorcycle', say: 'And the blue whale. Thirty meters. The largest animal that has ever lived.' },
  { type: 'ending', world: 'ocean', model: 'whale', title: 'Protect them', subtitle: 'the giants still live with us' } ] } },
];
export const filmCode = spec => 'film(' + JSON.stringify(spec, null, 2) + ');\n';
// The spec inside film({...}) if the code is a plain storyboard, else null
export function readFilm(code) { const m = /^\s*film\((\{[\s\S]*\})\);?\s*$/.exec(code); if (!m) return null; try { const s = JSON.parse(m[1]); return Array.isArray(s.shots) ? s : null; } catch { return null; } }
