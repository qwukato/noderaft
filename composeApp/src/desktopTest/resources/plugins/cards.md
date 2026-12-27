Вот плагин «Тарифы», он создаёт секцию с карточками тарифов.

```json
{
  "name": "Тарифы",
  "id": "pricing-cards",
  "api": "1.0.0",
  "main": "code.js",
  "editorType": ["figma"]
}
```

```js
async function main() {
  await Promise.all([
    figma.loadFontAsync({ family: 'Inter', style: 'Regular' }),
    figma.loadFontAsync({ family: 'Inter', style: 'Medium' }),
    figma.loadFontAsync({ family: 'Inter', style: 'Semi Bold' }),
    figma.loadFontAsync({ family: 'Inter', style: 'Bold' }),
  ]);

  const hexToRgb = (hex) => {
    const n = parseInt(hex.slice(1), 16);
    return { r: ((n >> 16) & 255) / 255, g: ((n >> 8) & 255) / 255, b: (n & 255) / 255 };
  };
  const solid = (hex, opacity = 1) => [{ type: 'SOLID', color: hexToRgb(hex), opacity }];

  function text(characters, size, style = 'Regular', color = '#111111') {
    const t = figma.createText();
    t.fontName = { family: 'Inter', style };
    t.fontSize = size;
    t.characters = characters;
    t.fills = solid(color);
    t.lineHeight = { value: 140, unit: 'PERCENT' };
    return t;
  }

  const section = figma.createFrame();
  section.name = 'Pricing';
  section.layoutMode = 'VERTICAL';
  section.primaryAxisSizingMode = 'AUTO';
  section.counterAxisSizingMode = 'FIXED';
  section.resize(1200, 100);
  section.paddingTop = section.paddingBottom = 80;
  section.paddingLeft = section.paddingRight = 64;
  section.itemSpacing = 48;
  section.counterAxisAlignItems = 'CENTER';
  section.fills = [{
    type: 'GRADIENT_LINEAR',
    gradientTransform: [[0, 1, 0], [-1, 0, 1]],
    gradientStops: [{ position: 0, color: { ...hexToRgb('#F5F3FF'), a: 1 } }, { position: 1, color: { ...hexToRgb('#FFFFFF'), a: 1 } }],
  }];

  const head = figma.createFrame();
  head.name = 'Header'; head.layoutMode = 'VERTICAL'; head.itemSpacing = 12; head.counterAxisAlignItems = 'CENTER';
  head.primaryAxisSizingMode = 'AUTO'; head.counterAxisSizingMode = 'AUTO'; head.fills = [];
  const title = text('Простые тарифы', 48, 'Bold'); title.letterSpacing = { value: -2, unit: 'PERCENT' };
  const sub = text('Начните бесплатно, растите без ограничений', 18, 'Regular', '#666666');
  head.appendChild(title); head.appendChild(sub);
  sub.setRangeFontName(0, 17, { family: 'Inter', style: 'Semi Bold' });
  sub.setRangeFills(0, 17, solid('#6D28D9'));
  section.appendChild(head);

  const row = figma.createFrame();
  row.name = 'Cards'; row.layoutMode = 'HORIZONTAL'; row.itemSpacing = 24; row.fills = [];
  section.appendChild(row);
  row.layoutSizingHorizontal = 'FILL'; row.layoutSizingVertical = 'HUG';

  const plans = [
    { name: 'Старт', price: '0 ₽', features: ['1 проект', '100 МБ места', 'Поддержка сообщества'] },
    { name: 'Про', price: '690 ₽', features: ['Проекты без ограничений', '50 ГБ места', 'Приоритетная поддержка', 'История версий'], hot: true },
    { name: 'Команда', price: '1 990 ₽', features: ['Всё из «Про»', 'Общие библиотеки', 'Роли и доступы'] },
  ];

  for (const p of plans) {
    const card = figma.createFrame();
    card.name = p.name; card.layoutMode = 'VERTICAL'; card.itemSpacing = 20; card.cornerRadius = 24;
    card.paddingTop = card.paddingBottom = card.paddingLeft = card.paddingRight = 32;
    card.fills = solid(p.hot ? '#6D28D9' : '#FFFFFF');
    card.strokes = solid('#E5E7EB'); card.strokeWeight = p.hot ? 0 : 1; card.strokeAlign = 'INSIDE';
    card.effects = p.hot ? [{ type: 'DROP_SHADOW', color: { ...hexToRgb('#6D28D9'), a: 0.35 }, offset: { x: 0, y: 16 }, radius: 40, spread: -8, visible: true, blendMode: 'NORMAL' }] : [];
    row.appendChild(card);
    card.layoutSizingHorizontal = 'FILL'; card.layoutSizingVertical = 'FILL';
    const ink = p.hot ? '#FFFFFF' : '#111111';
    card.appendChild(text(p.name, 20, 'Semi Bold', ink));
    const price = text(p.price + ' / мес', 40, 'Bold', ink);
    price.setRangeFontSize(p.price.length, price.characters.length, 16);
    price.setRangeFontName(p.price.length, price.characters.length, { family: 'Inter', style: 'Regular' });
    card.appendChild(price);
    const list = figma.createFrame(); list.name = 'Features'; list.layoutMode = 'VERTICAL'; list.itemSpacing = 12; list.fills = [];
    card.appendChild(list); list.layoutSizingHorizontal = 'FILL'; list.layoutGrow = 1;
    for (const f of p.features) {
      const line = figma.createFrame(); line.name = 'Feature'; line.layoutMode = 'HORIZONTAL'; line.itemSpacing = 10; line.counterAxisAlignItems = 'CENTER'; line.fills = [];
      const check = figma.createVector();
      check.vectorPaths = [{ windingRule: 'NONE', data: 'M 0 4.5 L 4 8.5 L 12 0' }];
      check.strokes = solid(p.hot ? '#C4B5FD' : '#6D28D9'); check.strokeWeight = 2; check.strokeCap = 'ROUND'; check.strokeJoin = 'ROUND';
      line.appendChild(check);
      const label = text(f, 15, 'Regular', p.hot ? '#EDE9FE' : '#444444'); label.textAutoResize = 'HEIGHT';
      line.appendChild(label); list.appendChild(line);
      line.layoutSizingHorizontal = 'FILL'; label.layoutSizingHorizontal = 'FILL';
    }
    const button = figma.createFrame(); button.name = 'Button'; button.layoutMode = 'HORIZONTAL'; button.primaryAxisAlignItems = 'CENTER'; button.counterAxisAlignItems = 'CENTER';
    button.paddingTop = button.paddingBottom = 14; button.cornerRadius = 999; button.fills = solid(p.hot ? '#FFFFFF' : '#6D28D9');
    button.appendChild(text('Выбрать', 16, 'Medium', p.hot ? '#6D28D9' : '#FFFFFF'));
    card.appendChild(button); button.layoutSizingHorizontal = 'FILL';
    if (p.hot) {
      const badge = figma.createFrame(); badge.name = 'Badge'; badge.layoutMode = 'HORIZONTAL'; badge.paddingLeft = badge.paddingRight = 12; badge.paddingTop = badge.paddingBottom = 6; badge.cornerRadius = 12;
      badge.fills = solid('#FBBF24'); badge.appendChild(text('Популярный', 12, 'Semi Bold'));
      card.appendChild(badge); badge.layoutPositioning = 'ABSOLUTE'; badge.constraints = { horizontal: 'MAX', vertical: 'MIN' };
      badge.x = card.width - badge.width - 24; badge.y = 24;
    }
  }

  section.x = Math.round(figma.viewport.center.x - section.width / 2);
  section.y = Math.round(figma.viewport.center.y - section.height / 2);
  figma.currentPage.selection = [section];
  figma.viewport.scrollAndZoomIntoView([section]);
  console.log(section.width, section.height, row.children.map(c => [c.width, c.height]));
  figma.closePlugin('Секция с тарифами готова ✨');
}
main();
```

Скопируйте ответ в приложение, и всё заработает.
