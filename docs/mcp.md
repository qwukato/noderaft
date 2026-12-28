# Noderaft and AI over MCP

Turn on **Settings → Access for AI (MCP)** and copy the address. It holds a key: give it to nobody.

```
claude mcp add --transport http noderaft http://127.0.0.1:47830/mcp/<key>
```

For Cursor and others that read a JSON file:

```json
{ "mcpServers": { "noderaft": { "url": "http://127.0.0.1:47830/mcp/<key>" } } }
```

Open a design, then ask the AI. Its tools:

- `get_design` — the layers as a tree, with their ids
- `get_screenshot` — a picture of a layer or of the page
- `get_code` — a layer as HTML, CSS, SVG, Compose or Android XML
- `run_code` — JavaScript with the Figma Plugin API; one call is one step of undo

On a computer only programs of that computer can connect. On an Android phone the address works in the same Wi-Fi, and the connection isn't encrypted: use it in a network you trust. There is no MCP on an iPhone, which puts apps to sleep.
