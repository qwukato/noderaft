Напиши плагин для Figma. Он будет работать в приложении Noderaft, которое понимает те же плагины, поэтому пиши строго по официальному Figma Plugin API (https://www.figma.com/plugin-docs/api/).

Правила:
1. Обычный современный JavaScript (не TypeScript), без npm, import и сборки. Всё, что нужно плагину, — в самих файлах.
2. Ответ — ровно эти блоки кода, каждый целиком, без сокращений вроде «остальное без изменений»:
   ```json — manifest.json: name, api "1.0.0", main "code.js", editorType ["figma"], а если есть окно — ui "ui.html"
   ```js — code.js
   ```html — ui.html, только если плагину нужно окно (стили и скрипт внутри файла)
3. Перед записью текста: await figma.loadFontAsync(...). Для нового текста — { family: "Inter", style: "Regular" }.
4. Цвета — от 0 до 1. fills, strokes и effects меняй целиком новым массивом. Прозрачность заливки — opacity рядом с color, не внутри.
5. Для макетов используй auto layout: layoutMode, itemSpacing, padding…, layoutSizingHorizontal / layoutSizingVertical = "HUG" | "FILL" | "FIXED" (FILL — после appendChild).
6. Окно открывай так: figma.showUI(__html__, { width, height, themeColors: true }). В стилях бери цвета приложения: var(--figma-color-bg), --figma-color-bg-secondary, --figma-color-bg-brand, --figma-color-text, --figma-color-text-secondary, --figma-color-text-onbrand, --figma-color-border. Из окна в плагин: parent.postMessage({ pluginMessage: … }, "*"), обратно: figma.ui.postMessage(…) и window.onmessage = e => e.data.pluginMessage.
7. Без окна плагин в конце вызывает figma.closePlugin("что сделано"). Если ничего не выделено, а нужно, — объясни через figma.notify.
8. Окно должно помещаться и на телефоне: ширина не больше 360, элементы не мельче 40 px.
9. Нет team library, FigJam, виджетов и платежей. Для сети укажи адреса в manifest.json: "networkAccess": { "allowedDomains": ["https://…"] }.

Что должен делать плагин:
