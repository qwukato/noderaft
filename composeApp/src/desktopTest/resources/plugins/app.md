```javascript
// Banking app screen generator
(async () => {
  const fonts = ['Regular', 'Medium', 'Semi Bold', 'Bold'];
  for (const style of fonts) await figma.loadFontAsync({ family: 'Inter', style });
  const rgb = (h) => ({ r: parseInt(h.slice(1, 3), 16) / 255, g: parseInt(h.slice(3, 5), 16) / 255, b: parseInt(h.slice(5, 7), 16) / 255 });

  // variables
  const collection = figma.variables.createVariableCollection('Bank');
  collection.renameMode(collection.modes[0].modeId, 'Light');
  const dark = collection.addMode('Dark');
  const v = {};
  for (const [name, l, d] of [['bg', '#F6F7FB', '#0E0F13'], ['surface', '#FFFFFF', '#1A1C22'], ['ink', '#0E0F13', '#F6F7FB'], ['muted', '#7A7F8C', '#9AA0AE'], ['brand', '#3B5BFF', '#7C93FF']]) {
    const x = figma.variables.createVariable(name, collection, 'COLOR');
    x.setValueForMode(collection.modes[0].modeId, rgb(l)); x.setValueForMode(dark, rgb(d)); v[name] = x;
  }
  const paint = (x) => [figma.variables.setBoundVariableForPaint({ type: 'SOLID', color: { r: 0, g: 0, b: 0 } }, 'color', x)];

  // text style
  const h1 = figma.createTextStyle(); h1.name = 'Heading/H1'; h1.fontName = { family: 'Inter', style: 'Bold' }; h1.fontSize = 34; h1.letterSpacing = { unit: 'PERCENT', value: -2 }; h1.lineHeight = { unit: 'PIXELS', value: 40 };

  const t = (s, size, style, color) => { const n = figma.createText(); n.fontName = { family: 'Inter', style }; n.characters = s; n.fontSize = size; n.fills = paint(color); return n; };
  const stack = (dir, gap = 0, pad = 0) => { const f = figma.createFrame(); f.layoutMode = dir; f.itemSpacing = gap; f.paddingLeft = f.paddingRight = f.paddingTop = f.paddingBottom = pad; f.primaryAxisSizingMode = 'AUTO'; f.counterAxisSizingMode = 'AUTO'; f.fills = []; f.clipsContent = false; return f; };

  // button component set
  const variants = [];
  for (const kind of ['Primary', 'Secondary']) for (const state of ['Default', 'Pressed']) {
    const c = figma.createComponent(); c.name = `Kind=${kind}, State=${state}`;
    c.layoutMode = 'HORIZONTAL'; c.primaryAxisAlignItems = 'CENTER'; c.counterAxisAlignItems = 'CENTER'; c.itemSpacing = 8;
    c.paddingLeft = c.paddingRight = 20; c.paddingTop = c.paddingBottom = 14; c.cornerRadius = 16;
    c.fills = kind === 'Primary' ? paint(v.brand) : paint(v.surface); c.opacity = state === 'Pressed' ? 0.7 : 1;
    const label = t('Label', 16, 'Semi Bold', kind === 'Primary' ? v.surface : v.ink); label.name = 'Label'; c.appendChild(label);
    variants.push(c);
  }
  const set = figma.combineAsVariants(variants, figma.currentPage); set.name = 'Button';
  set.layoutMode = 'HORIZONTAL'; set.itemSpacing = 16; set.paddingLeft = set.paddingRight = set.paddingTop = set.paddingBottom = 16; set.primaryAxisSizingMode = 'AUTO'; set.counterAxisSizingMode = 'AUTO';
  const key = set.addComponentProperty('Text', 'TEXT', 'Label');
  for (const c of set.children) c.findOne(n => n.name === 'Label').componentPropertyReferences = { characters: key };
  set.x = 500; set.y = 0;
  const button = (text, props) => { const i = set.defaultVariant.createInstance(); i.setProperties({ [key]: text, ...props }); return i; };

  const screen = figma.createFrame(); screen.name = 'Home'; screen.resize(390, 844); screen.fills = paint(v.bg); screen.cornerRadius = 40; screen.layoutMode = 'VERTICAL'; screen.itemSpacing = 24;
  screen.primaryAxisSizingMode = 'FIXED'; screen.counterAxisSizingMode = 'FIXED'; screen.paddingTop = 60; screen.paddingLeft = screen.paddingRight = 20; screen.paddingBottom = 34; screen.clipsContent = true;
  const full = (n) => { n.layoutSizingHorizontal = 'FILL'; return n; };
  const add = (p, ...k) => { for (const x of k) p.appendChild(x); return p; };

  // top bar
  const bar = stack('HORIZONTAL', 12); bar.name = 'Top bar'; screen.appendChild(bar); full(bar); bar.primaryAxisAlignItems = 'SPACE_BETWEEN'; bar.counterAxisAlignItems = 'CENTER';
  const hi = stack('VERTICAL', 2); add(hi, t('Доброе утро,', 14, 'Regular', v.muted), t('Алиса', 20, 'Semi Bold', v.ink));
  const avatar = figma.createEllipse(); avatar.resize(44, 44); avatar.fills = [{ type: 'GRADIENT_LINEAR', gradientStops: [{ position: 0, color: { r: 1, g: .55, b: .4, a: 1 } }, { position: 1, color: { r: .8, g: .3, b: 1, a: 1 } }], gradientTransform: [[1, 0, 0], [0, 1, 0]] }];
  add(bar, hi, avatar);

  // card
  const card = stack('VERTICAL', 28, 24); card.name = 'Card'; screen.appendChild(card); full(card); card.cornerRadius = 28; card.clipsContent = true;
  card.fills = [{ type: 'GRADIENT_LINEAR', gradientTransform: [[0.7, 0.7, -0.2], [-0.7, 0.7, 0.5]], gradientStops: [{ position: 0, color: { ...rgb('#3B5BFF'), a: 1 } }, { position: 1, color: { ...rgb('#8B5CF6'), a: 1 } }] }];
  card.effects = [{ type: 'DROP_SHADOW', color: { ...rgb('#3B5BFF'), a: .35 }, offset: { x: 0, y: 12 }, radius: 32, visible: true, blendMode: 'NORMAL' }];
  const white = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 } }];
  const balance = stack('VERTICAL', 4); const small = t('Баланс', 14, 'Medium', v.ink); small.fills = [{ ...white[0], opacity: .7 }];
  const sum = figma.createText(); sum.textStyleId = h1.id; sum.characters = '128 450 ₽'; sum.fills = white; add(balance, small, sum);
  const bottom = stack('HORIZONTAL'); bottom.primaryAxisAlignItems = 'SPACE_BETWEEN';
  const num = t('•••• 4821', 16, 'Medium', v.ink); num.fills = white;
  const a = figma.createEllipse(), b = figma.createEllipse(); a.resize(28, 28); b.resize(28, 28); a.fills = [{ type: 'SOLID', color: rgb('#FF5F57') }]; b.fills = [{ type: 'SOLID', color: rgb('#FFBD2E') }]; b.x = 18; b.opacity = .85;
  const logo = figma.group([a, b], figma.currentPage); logo.name = 'Logo'; add(bottom, num, logo);
  add(card, balance, bottom); full(bottom);
  const blob = figma.createStar(); blob.pointCount = 8; blob.innerRadius = .8; blob.resize(180, 180); blob.fills = [{ type: 'SOLID', color: { r: 1, g: 1, b: 1 }, opacity: .08 }]; card.appendChild(blob); blob.layoutPositioning = 'ABSOLUTE'; blob.x = card.width - 120; blob.y = -50;

  // buttons
  const row = stack('HORIZONTAL', 12); screen.appendChild(row); full(row);
  for (const [s, p] of [['Перевести', { Kind: 'Primary' }], ['Пополнить', { Kind: 'Secondary' }]]) { const i = button(s, p); row.appendChild(i); i.layoutSizingHorizontal = 'FILL'; }

  // list
  const list = stack('VERTICAL', 0, 4); list.name = 'History'; screen.appendChild(list); full(list); list.fills = paint(v.surface); list.cornerRadius = 24; list.paddingLeft = list.paddingRight = 16;
  const icon = { food: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M6 3v7a3 3 0 0 0 6 0V3M9 13v8M18 3c-2 2-3 5-3 8h3v10" stroke="#3B5BFF" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>', taxi: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><rect x="3" y="10" width="18" height="8" rx="2" stroke="#3B5BFF" stroke-width="2"/><path d="M6 10l2-5h8l2 5" stroke="#3B5BFF" stroke-width="2"/><circle cx="7.5" cy="18.5" r="1.5" fill="#3B5BFF"/><circle cx="16.5" cy="18.5" r="1.5" fill="#3B5BFF"/></svg>', plus: '<svg width="24" height="24" viewBox="0 0 24 24"><path d="M12 5v14M5 12h14" stroke="#3B5BFF" stroke-width="2" stroke-linecap="round"/></svg>' };
  const items = [['food', 'Кофейня', 'Сегодня, 09:12', '−320 ₽'], ['taxi', 'Такси', 'Вчера, 21:40', '−540 ₽'], ['plus', 'Зарплата', '25 декабря', '+95 000 ₽']];
  items.forEach(([k, name, when, much], n) => {
    const line = stack('HORIZONTAL', 12); line.name = name; list.appendChild(line); full(line); line.counterAxisAlignItems = 'CENTER'; line.paddingTop = line.paddingBottom = 14;
    if (n < items.length - 1) { line.strokes = [{ type: 'SOLID', color: rgb('#7A7F8C'), opacity: .2 }]; line.strokeTopWeight = 0; line.strokeLeftWeight = 0; line.strokeRightWeight = 0; line.strokeBottomWeight = 1; line.strokeAlign = 'INSIDE'; }
    const box = stack('HORIZONTAL', 0, 10); box.fills = [{ type: 'SOLID', color: rgb('#3B5BFF'), opacity: .1 }]; box.cornerRadius = 14; box.appendChild(figma.createNodeFromSvg(icon[k]));
    const mid = stack('VERTICAL', 2); add(mid, t(name, 16, 'Medium', v.ink), t(when, 13, 'Regular', v.muted));
    add(line, box, mid, t(much, 16, 'Semi Bold', much[0] === '+' ? v.brand : v.ink)); mid.layoutGrow = 1;
  });

  // tags that wrap
  const tags = stack('HORIZONTAL', 8); tags.layoutWrap = 'WRAP'; tags.counterAxisSpacing = 8; screen.appendChild(tags); full(tags);
  for (const s of ['Еда', 'Транспорт', 'Подписки', 'Здоровье', 'Дом', 'Путешествия']) { const c = stack('HORIZONTAL', 0, 0); c.paddingLeft = c.paddingRight = 14; c.paddingTop = c.paddingBottom = 8; c.cornerRadius = 20; c.fills = paint(v.surface); c.appendChild(t(s, 14, 'Medium', v.ink)); tags.appendChild(c); }

  const night = screen.clone(); night.name = 'Home / Dark'; night.x = 430; night.setExplicitVariableModeForCollection(collection, dark); night.y = 120;
  console.log('screen', screen.width, screen.height, 'list', list.height, 'tags', tags.height, 'row', row.children.map(c => c.width));
  figma.closePlugin('Готово');
})().catch(e => { console.error(e); figma.closePlugin('Ошибка: ' + e.message); });
```
