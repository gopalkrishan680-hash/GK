// Finds names in AI-written code that do not exist, all at once, so that one repair can fix them together.
import { parse } from 'acorn';

const API = 'video film input W H ctx THREE scene camera world model say sound music clamp lerp ease progress random background glow circle rect line lightGlow text captions character cube ball rod ring group ground lights sky label3D helpers'.split(' ');
export function lint(code, api = API) {
  let tree; try { tree = parse(code, { ecmaVersion: 2022, allowReturnOutsideFunction: true }); } catch (e) { return e.message; }
  const declared = new Set(), used = new Set(), shadow = new Set();
  const names = p => !p ? [] : p.type === 'Identifier' ? [p.name] : p.type === 'ObjectPattern' ? p.properties.flatMap(q => names(q.value || q.argument)) : p.type === 'ArrayPattern' ? p.elements.flatMap(names) : p.type === 'AssignmentPattern' ? names(p.left) : p.type === 'RestElement' ? names(p.argument) : [];
  const calls = (n, name) => n && typeof n === 'object' && (n.type === 'CallExpression' && n.callee.name === name || Object.values(n).some(v => calls(v, name)));
  (function walk(n, parent, key) {
    if (!n || typeof n !== 'object') return;
    if (Array.isArray(n)) return n.forEach(x => walk(x, parent, key));
    if (n.type === 'VariableDeclarator') for (const x of names(n.id)) { declared.add(x); if (api.includes(x) && calls(n.init, x)) shadow.add(x); }
    if (/Function/.test(n.type)) { if (n.id) declared.add(n.id.name); n.params.flatMap(names).forEach(x => declared.add(x)); }
    if (n.type === 'ClassDeclaration') declared.add(n.id.name);
    if (n.type === 'CatchClause') names(n.param).forEach(x => declared.add(x));
    if (n.type === 'Identifier' && !(parent?.type === 'MemberExpression' && key === 'property' && !parent.computed) && !(/^(Property|MethodDefinition|PropertyDefinition)$/.test(parent?.type) && key === 'key' && !parent.computed) && !/Label|Break|Continue/.test(parent?.type)) used.add(n.name);
    for (const k of Object.keys(n)) if (k !== 'type') walk(n[k], n, k);
  })(tree);
  const missing = [...used].filter(x => !declared.has(x) && !api.includes(x) && !(x in globalThis) && x !== 'arguments');
  return [missing.length && `these names do not exist: ${missing.join(', ')}. Use only the listed helpers or define them`, shadow.size && `a variable must not have the name of a helper: ${[...shadow].join(', ')}`].filter(Boolean).join('; ');
}

// "const progress = progress(t, 0, 2)" is a favourite mistake of small models: the new name hides the helper.
// The call is pointed at helpers.progress instead, which the engine also offers.
export function mend(code, api = API) {
  let tree; try { tree = parse(code, { ecmaVersion: 2022, allowReturnOutsideFunction: true }); } catch { return code; }
  const at = new Set();
  const calls = (n, name) => { if (!n || typeof n !== 'object') return; if (n.type === 'CallExpression' && n.callee.name === name) at.add(n.callee.start); Object.values(n).forEach(v => calls(v, name)); };
  (function walk(n) {
    if (!n || typeof n !== 'object') return;
    if (n.type === 'VariableDeclarator' && n.id.type === 'Identifier' && api.includes(n.id.name)) calls(n.init, n.id.name);
    Object.values(n).forEach(walk);
  })(tree);
  for (const i of [...at].sort((a, b) => b - a)) code = code.slice(0, i) + 'helpers.' + code.slice(i);
  return code;
}
