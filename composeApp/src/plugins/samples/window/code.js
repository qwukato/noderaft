// {{The plugin’s window is ui.html; they speak through messages|Окно плагина — ui.html; они общаются сообщениями}}

figma.showUI(__html__, { width: 300, height: 190, themeColors: true })

figma.ui.onmessage = msg => {
  if (msg.type === 'create') {
    const nodes = []
    for (let i = 0; i < msg.count; i++) {
      const rect = figma.createRectangle()
      rect.x = i * 120
      rect.cornerRadius = 24
      rect.fills = [{ type: 'SOLID', color: { r: 0.62, g: 0.54, b: 1 } }]
      nodes.push(rect)
    }
    figma.currentPage.selection = nodes
    figma.viewport.scrollAndZoomIntoView(nodes)
  }
}
