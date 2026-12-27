// Understands sizes such as "1.2 million km", "90 yojanas" or "6 feet"
const UNITS = { mm: .001, cm: .01, m: 1, meter: 1, meters: 1, metre: 1, metres: 1, km: 1e3, kilometer: 1e3, kilometers: 1e3, ft: .3048, foot: .3048, feet: .3048, inch: .0254, inches: .0254, mile: 1609.344, miles: 1609.344, yojana: 13e3, yojanas: 13e3, au: 1.495978707e11, ly: 9.4607e15, 'light year': 9.4607e15, 'light years': 9.4607e15, 'light-years': 9.4607e15 };
const SCALE = { thousand: 1e3, lakh: 1e5, million: 1e6, crore: 1e7, billion: 1e9, trillion: 1e12 };
// "1.2 million km", "90 yojanas", "6 feet", 1.8 -> metres
export function metres(v) {
  if (v === undefined || v === null || v === '') return null;
  if (typeof v === 'number') return v;
  if (/infinit|endless|∞/i.test(v)) return Infinity;
  const m = /(-?[\d.,]+)\s*(thousand|lakh|million|crore|billion|trillion)?\s*([a-z][a-z -]*)?/i.exec(v);
  if (!m) return null;
  const n = parseFloat(m[1].replace(/,/g, '')), u = UNITS[(m[3] || 'm').trim().toLowerCase()];
  if (isNaN(n) || !u) return null;
  return n * (SCALE[m[2]?.toLowerCase()] || 1) * u;
}
