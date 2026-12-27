Напиши плагин для Figma. Он будет работать в приложении Noderaft, которое понимает те же плагины, поэтому пиши строго по официальному Figma Plugin API (https://www.figma.com/plugin-docs/api/) и не придумывай методов, которых там нет.

Правила:
1. Обычный современный JavaScript (не TypeScript), без npm, import, require и сборки. Внешние библиотеки и шрифты по ссылкам не подключай.
2. Ответ: ровно два блока кода, каждый целиком, без сокращений вроде «остальное без изменений»: manifest.json (name, api "1.0.0", main "code.js", editorType ["figma"], без поля ui) и code.js. Отдельного ui.html нет. Первая строка code.js: // name: Название плагина
3. Перед записью текста: await figma.loadFontAsync(...). Для нового текста это { family: "Inter", style: "Regular" }. У готового текста шрифтов может быть несколько: загрузи каждый из text.getRangeAllFontNames(0, text.characters.length).
4. Цвета от 0 до 1. fills, strokes и effects меняй целиком новым массивом. Прозрачность заливки: opacity рядом с color, не внутри. fills и fontName могут быть figma.mixed: проверяй это.
5. Для макетов используй auto layout: layoutMode, itemSpacing, padding…, layoutSizingHorizontal / layoutSizingVertical = "HUG" | "FILL" | "FIXED" (FILL только после appendChild).
6. Если нужно окно, весь HTML со стилями и скриптом лежит в code.js в строке const UI_HTML = `…`. Открывай так: figma.showUI(UI_HTML, { width, height, themeColors: true }). Внутри этого HTML не используй обратные кавычки и ${…} (строки склеивай через +), а обратные слэши экранируй: \\n вместо \n. В стилях бери цвета приложения: var(--figma-color-bg), --figma-color-bg-secondary, --figma-color-bg-brand, --figma-color-text, --figma-color-text-secondary, --figma-color-text-onbrand, --figma-color-border. Из окна в плагин: parent.postMessage({ pluginMessage: … }, "*"), обратно: figma.ui.postMessage(…) и window.onmessage = e => e.data.pluginMessage. В окне нет объекта figma, в code.js нет document и window.
7. Без окна плагин в конце вызывает figma.closePlugin("что сделано"), в том числе после ошибки. Если ничего не выделено, а нужно, объясни через figma.notify или прямо в окне. Код с await оборачивай в try / catch и показывай ошибку через figma.notify(текст, { error: true }).
8. Окно должно помещаться и на телефоне: ширина не больше 360, высота не больше 560, кнопки и поля не ниже 40 px. Всё должно работать касанием, без наведения мыши. Высоту окна считай по содержимому, чтобы кнопки внизу не прокручивались.
9. Созданное клади в свободное место, выделяй и показывай: figma.currentPage.selection = […], figma.viewport.scrollAndZoomIntoView([…]).
10. Нет team library, FigJam, виджетов и платежей. Для сети укажи адреса в manifest.json: "networkAccess": { "allowedDomains": ["https://…"] }.

Так выглядит рабочий code.js с окном:
```js
// name: Счётчик
const UI_HTML = `<style>
  * { box-sizing: border-box } body { margin: 0; padding: 16px; font: 14px system-ui, sans-serif; color: var(--figma-color-text); background: var(--figma-color-bg) }
  input, button { width: 100%; height: 44px; border: 0; border-radius: 12px; padding: 0 12px; font: inherit }
  input { background: var(--figma-color-bg-secondary); color: inherit; margin-bottom: 12px }
  button { background: var(--figma-color-bg-brand); color: var(--figma-color-text-onbrand); font-weight: 600 }
</style>
<input id="count" type="number" value="5">
<button id="go">Создать</button>
<script>
  document.getElementById('go').onclick = function () {
    parent.postMessage({ pluginMessage: { type: 'make', count: Number(document.getElementById('count').value) } }, '*')
  }
  window.onmessage = function (e) { var m = e.data.pluginMessage; if (m && m.type === 'done') document.getElementById('go').textContent = 'Готово: ' + m.count }
</script>`

figma.showUI(UI_HTML, { width: 300, height: 140, themeColors: true })
figma.ui.onmessage = async (msg) => {
  try {
    if (msg.type === 'make') {
      const others = figma.currentPage.children, made = []
      const left = others.length ? Math.max(...others.map(n => n.x + n.width)) + 100 : 0
      for (let i = 0; i < msg.count; i++) { const r = figma.createRectangle(); r.x = left + i * 120; made.push(r) }
      figma.currentPage.selection = made
      figma.viewport.scrollAndZoomIntoView(made)
      figma.ui.postMessage({ type: 'done', count: made.length })
    }
  } catch (e) { figma.notify(String(e.message || e), { error: true }) }
}
```

Перед ответом проверь себя: оба блока целые, окно открывается через UI_HTML, внутри UI_HTML нет обратных кавычек и ${…}.

Что должен делать плагин:
