// {{A plugin changes the design through “figma”: https://www.figma.com/plugin-docs|Плагин меняет дизайн через «figma»: https://www.figma.com/plugin-docs}}

const selected = figma.currentPage.selection

if (selected.length === 0) {
  figma.notify('{{Select a layer first|Сначала выделите слой}}')
} else {
  for (const node of selected) {
    if ('opacity' in node) node.opacity = 0.5
  }
  figma.notify('{{Done|Готово}}')
}

figma.closePlugin()
