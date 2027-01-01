// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.editor

import androidx.compose.ui.text.TextMeasurer
import app.maket.model.Node
import app.maket.model.NodeType
import app.maket.model.OverlaySettings
import app.maket.model.ProtoAction
import app.maket.model.ProtoAnim
import app.maket.model.Reaction
import app.maket.model.allInteractions
import app.maket.model.canonical
import app.maket.model.corners
import app.maket.model.depth
import app.maket.model.descendantIds
import app.maket.model.hasInteractions
import app.maket.model.isEffectivelyVisible
import app.maket.ui.tr
import kotlinx.coroutines.launch
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

// The prototype as one HTML file that opens in any browser: every screen as a picture, the layers that
// react as hotspots over it, and a small script that plays the same interactions — taps, holds, hovers,
// keys, timers, overlays and the same transitions with the same easing (springs become CSS linear()).

private fun js(s: String): String = buildString {
    append('"')
    for (c in s) when (c) {
        '\\' -> append("\\\\")
        '"' -> append("\\\"")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        '<' -> append("\\u003c")
        else -> if (c.code < 0x20) append("\\u" + c.code.toString(16).padStart(4, '0')) else append(c)
    }
    append('"')
}

private fun num(f: Float): String = ((f * 100f).toInt() / 100f).let { if (it == it.toInt().toFloat()) it.toInt().toString() else it.toString() }

private fun rgba(c: Long): String {
    val a = ((c shr 24) and 0xFF) / 255f
    return "rgba(${(c shr 16) and 0xFF},${(c shr 8) and 0xFF},${c and 0xFF},${num(a)})"
}

/** The interaction's easing as CSS: a cubic-bezier, or a spring sampled into linear(). */
private fun cssEasing(r: Reaction): String {
    val b = r.easing.bezierOf(r.bezier)
    if (b != null) return "cubic-bezier(${b.joinToString(",") { num(it) }})"
    return "linear(" + (0..40).joinToString(",") { num(r.ease(it / 40f)) } + ")"
}

private fun interactionJson(r0: Reaction, top: Node, map: Map<String, Node>): String {
    val r = r0.canonical()
    val ty = if (r.action == ProtoAction.SCROLL_TO) r.target?.let { map[it] }?.let { num(it.y - top.y) } else null
    return "{" + listOf(
        "t" to js(r.trigger.name), "a" to js(r.action.name), "to" to (r.target?.let { js(it) } ?: "null"),
        "url" to js(r.url), "anim" to js(if (r.anim == ProtoAnim.SMART) "DISSOLVE" else r.anim.name), "dir" to js(r.dir.name),
        "ease" to js(cssEasing(r)), "ms" to r.motionMillis().coerceAtLeast(1).toString(),
        "delay" to r.delay.toString(), "key" to js(r.key), "ty" to (ty ?: "null"),
    ).joinToString(",") { (k, v) -> "\"$k\":$v" } + "}"
}

/** Screens that move, each as a short film. */
internal suspend fun EditorState.screenFilms(): Map<String, ByteArray> {
    if (!app.maket.platform.canFilm) return emptyMap()
    val list = page.nodes; val scene = app.maket.motion.MotionScene(list); val out = LinkedHashMap<String, ByteArray>(); val doc = document
    if (scene.isStill) return out
    val at = app.maket.platform.appDataDir() + "/film/page.mp4"
    for (f in list) {
        if (f.parentId != null || f.type != NodeType.FRAME || f.rotation != 0f || !f.visible || scene.times.none { scene.screenOf(it) == f.id }) continue
        val wish = FilmWish(FilmKind.MP4, short = minOf(f.w, f.h).times(2f).coerceIn(360f, 1080f).toInt(), fps = 60)
        val sound = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { filmSound(wish, list, f.id) }
        val ground = f.fills.firstOrNull { it.visible && it.type == app.maket.model.FillType.SOLID }?.color ?: 0xFFFFFFFF
        if (makeFilm(wish, doc, list, f.id, at, androidx.compose.ui.graphics.Color(ground or 0xFF000000), sound) {}) app.maket.platform.readBinaryFile(at)?.let { out[f.id] = it }
        app.maket.platform.deleteFile(at)
    }
    return out
}

/** Builds the page; the pictures are rendered here (on the caller's thread). [films]: what was made by [screenFilms]. */
@OptIn(ExperimentalEncodingApi::class)
fun EditorState.prototypeHtml(measurer: TextMeasurer, films: Map<String, ByteArray> = emptyMap()): String? = atRest {
    val frames = topFrames().filter { it.rotation == 0f }.sortedWith(compareBy({ it.y }, { it.x }))
    if (frames.isEmpty()) return null
    val design = nodes
    val scene = app.maket.motion.MotionScene(design, ::fitTexts)
    val framesJson = frames.mapNotNull { f ->
        // (until its film comes up, a screen that moves stands as it is at the start)
        val all = if (f.id in films) scene.at(f.id, 0f).nodes else design
        val map = if (all === design) nodeMap else all.associateBy { it.id }
        val s = minOf(2f, 2400f / maxOf(f.w, f.h).coerceAtLeast(1f))
        // The frame alone, cut exactly to its edges (its own shadow and outline left out)
        val bare = f.copy(effects = emptyList(), shadow = null, strokes = emptyList(), clip = true)
        val ids = all.descendantIds(f.id)
        // Frames that scroll inside the screen (the outermost ones): their content is a picture of its own that moves,
        // and what is painted over them comes after them, in pictures of its own too
        val tree = buildTree(all)
        val painted = ArrayList<Node>()
        val movers = ArrayList<Node>()
        fun walk(n: Node, inMover: Boolean) {
            painted += n
            val m = !inMover && n.id != f.id && n.type == app.maket.model.NodeType.FRAME && n.overflow != 0 && n.rotation == 0f && n.tiltX == 0f && n.tiltY == 0f && map.isEffectivelyVisible(n) && scrollRange(all, n).getDistance() > 0.5f
            if (m) movers += n
            for (k in tree[n.id].orEmpty()) walk(k, inMover || m)
        }
        walk(f, false)
        val content = movers.associate { m -> m.id to tree[m.id].orEmpty().filter { !it.scrollFixed }.flatMap { all.descendantIds(it.id) + it.id }.toSet() }
        val moving = content.values.flatten().toSet()
        /** Which picture a layer is in: 0 — the screen's own, k — painted over the k-th scrolling frame. */
        val part = HashMap<String, Int>()
        var k = 0
        for (n in painted) { part[n.id] = k; if (n.id in content) k++ }
        fun picture(i: Int): ByteArray? {
            val holders = painted.filter { part[it.id] == i && it.id !in moving }.flatMap { n -> generateSequence(n.parentId?.let(map::get)) { p -> p.parentId?.let(map::get) }.map { it.id }.toList() }.toSet()
            if (i > 0 && painted.none { part[it.id] == i && it.id !in moving && it.visible }) return null
            val list = all.map { n ->
                if (n.id != f.id && n.id !in ids) n
                else if (n.id in moving) n.copy(visible = false)
                else if (part[n.id] == i) (if (n.id == f.id) bare else n)
                // (only holds what is painted here: nothing of its own)
                else if (n.id in holders) n.copy(fills = emptyList(), strokes = emptyList(), effects = emptyList(), shadow = null)
                else n.copy(visible = false)
            }
            return renderPng(listOf(list.first { it.id == f.id }), document, list, measurer, imageCache, s)
        }
        val png = picture(0) ?: return@mapNotNull null
        val hot = all.filter { it.id in ids && it.hasInteractions && map.isEffectivelyVisible(it) }
            .sortedBy { map.depth(it) }
        val spots = ArrayList<String>()
        val inside = HashMap<String, ArrayList<String>>()
        val above = HashMap<Int, ArrayList<String>>()
        // The frame's own taps cover all of it, under everything else
        val own = f.allInteractions
        if (own.any { it.trigger != app.maket.model.ProtoTrigger.AFTER_DELAY && it.trigger != app.maket.model.ProtoTrigger.KEY && it.trigger != app.maket.model.ProtoTrigger.MOTION_END }) {
            spots += "{\"x\":0,\"y\":0,\"w\":${num(f.w)},\"h\":${num(f.h)},\"i\":[${own.joinToString(",") { interactionJson(it, f, map) }}]}"
        }
        hot.forEach { n ->
            val c = n.corners()
            val l = c.minOf { it.x } - f.x
            val t = c.minOf { it.y } - f.y
            val r = c.maxOf { it.x } - f.x
            val b = c.maxOf { it.y } - f.y
            val mover = movers.firstOrNull { n.id in content.getValue(it.id) }
            val p = part[n.id] ?: 0
            (if (mover != null) inside.getOrPut(mover.id) { ArrayList() } else if (p > 0) above.getOrPut(p) { ArrayList() } else spots) += "{\"x\":${num(l)},\"y\":${num(t)},\"w\":${num(r - l)},\"h\":${num(b - t)},\"i\":[${n.allInteractions.joinToString(",") { interactionJson(it, f, map) }}]}"
        }
        val keys = (listOf(f) + all.filter { it.id in ids && it.hasInteractions }).flatMap { n ->
            n.allInteractions.filter { it.trigger == app.maket.model.ProtoTrigger.KEY && it.key.isNotEmpty() }.map { interactionJson(it, f, map) }
        }
        val lists = movers.mapIndexedNotNull { i, m ->
            val way = scrollRange(all, m)
            val big = m.copy(w = m.w + way.x, h = m.h + way.y, clip = true, fills = emptyList(), strokes = emptyList(), effects = emptyList(), shadow = null, layout = null, cornerRadius = 0f, cornerRadii = emptyList(), parentId = null)
            val fixed = tree[m.id].orEmpty().filter { it.scrollFixed }.map { it.id }.toSet()
            val sc = minOf(2f, 4000f / maxOf(big.w, big.h).coerceAtLeast(1f))
            val pic = renderPng(listOf(big), document, all.map { if (it.id == m.id) big else if (it.id in fixed) it.copy(visible = false) else it }, measurer, imageCache, sc) ?: return@mapIndexedNotNull null
            val over = picture(i + 1)
            "{\"x\":${num(m.x - f.x)},\"y\":${num(m.y - f.y)},\"w\":${num(m.w)},\"h\":${num(m.h)},\"r\":${num(m.cornerRadius)},\"cw\":${num(big.w)},\"ch\":${num(big.h)}," +
                "\"img\":\"data:image/png;base64,${Base64.Default.encode(pic)}\",\"hs\":[${inside[m.id].orEmpty().joinToString(",")}]," +
                "\"over\":${if (over == null) "null" else "\"data:image/png;base64,${Base64.Default.encode(over)}\""},\"ohs\":[${above[i + 1].orEmpty().joinToString(",")}]}"
        }
        val o = f.overlay ?: OverlaySettings()
        val bg = f.fills.firstOrNull { it.visible && it.type == app.maket.model.FillType.SOLID }?.color ?: 0xFFFFFFFF
        val line = f.timeline ?: app.maket.model.Timeline()
        val film = films[f.id]?.let { "\"mov\":\"data:video/mp4;base64,${Base64.Default.encode(it)}\",\"loop\":${line.loop != app.maket.model.MotionLoop.ONCE},\"st\":${js(line.start.name)}," } ?: ""
        "{\"id\":${js(f.id)},$film\"name\":${js(f.name)},\"w\":${num(f.w)},\"h\":${num(f.h)},\"bg\":${js(rgba(bg))}," +
            "\"img\":\"data:image/png;base64,${Base64.Default.encode(png)}\",\"hs\":[${spots.joinToString(",")}],\"sc\":[${lists.joinToString(",")}]," +
            "\"own\":[${own.joinToString(",") { interactionJson(it, f, map) }}],\"keys\":[${keys.joinToString(",")}]," +
            "\"ov\":{\"pos\":${js(o.position.name)},\"x\":${num(o.x)},\"y\":${num(o.y)},\"close\":${o.closeOutside},\"bg\":${js(if (o.background == 0L) "transparent" else rgba(o.background))}}}"
    }
    if (framesJson.isEmpty()) return null
    val flows = liveFlows().filter { fl -> frames.any { it.id == fl.frameId } }
    val start = flows.firstOrNull()?.frameId ?: frames.first().id
    val pageBg = page.protoBg.let { if (it == 0L) "#121016" else rgba(it) }
    val data = "{\"name\":${js(document.name)},\"start\":${js(start)},\"bg\":${js(pageBg)}," +
        "\"flows\":[${flows.joinToString(",") { "{\"name\":${js(it.name)},\"frame\":${js(it.frameId)}}" }}]," +
        "\"frames\":[${framesJson.joinToString(",")}]," +
        "\"t\":{\"back\":${js(tr("Back", "Назад"))},\"restart\":${js(tr("Restart", "Заново"))},\"hints\":${js(tr("Show what can be clicked", "Показать, что можно нажать"))},\"full\":${js(tr("Full screen", "Во весь экран"))}}}"
    return PAGE.replace("/*TITLE*/", document.name.replace("&", "&amp;").replace("<", "&lt;")).replace("/*DATA*/", data)
}

/** Saves the prototype as an HTML page and says where it went. */
fun EditorState.saveHtmlPrototype() {
    val m = measurer ?: return
    if (app.maket.platform.canFilm && !app.maket.motion.MotionScene(page.nodes).isStill) {
        toast(tr("Making the page: the screens that move become films…", "Готовлю страницу: анимированные экраны снимаются на видео…"))
        kotlinx.coroutines.MainScope().launch { saveHtml(m, screenFilms()) }
    } else saveHtml(m, emptyMap())
}

private fun EditorState.saveHtml(m: TextMeasurer, films: Map<String, ByteArray>) {
    val html = prototypeHtml(m, films)
    if (html == null) { toast(tr("Add a frame first", "Сначала добавьте фрейм")); return }
    val base = document.name.filter { it.isLetterOrDigit() || it == ' ' || it == '_' || it == '-' }.trim().ifEmpty { "Noderaft" }
    val name = "$base prototype.html"
    val where = app.maket.platform.exportFile(name, html.encodeToByteArray(), "text/html")
    if (where != null) notice = Notice(tr("Saved · ", "Сохранено · ") + name, tr("Opens in any browser — send it to anyone", "Открывается в любом браузере — можно отправить кому угодно") + "\n" + where, openable = true)
    else toast(tr("Couldn’t save", "Не удалось сохранить"))
}

private val PAGE = """<!doctype html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>/*TITLE*/</title>
<style>
html,body{margin:0;height:100%;overflow:hidden;font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;-webkit-user-select:none;user-select:none}
#stage{position:absolute;left:0;top:0;right:0;bottom:84px;display:flex;align-items:center;justify-content:center}
#view{position:relative;overflow:hidden;border-radius:14px;box-shadow:0 12px 48px rgba(0,0,0,.45);background:#000;touch-action:pan-x pan-y}
.scr{position:absolute;left:0;top:0;width:100%;height:100%;overflow-y:auto;overflow-x:hidden;scrollbar-width:none;-webkit-overflow-scrolling:touch}
.scr::-webkit-scrollbar{display:none}
.wrap{position:relative}
.sr{position:absolute;overflow:auto;scrollbar-width:none;-webkit-overflow-scrolling:touch}
.sr::-webkit-scrollbar{display:none}
.over{position:absolute;left:0;top:0;pointer-events:none}
.wrap img,.wrap video{display:block;width:100%;height:100%;pointer-events:none;-webkit-user-drag:none}
.hs{position:absolute;cursor:pointer;-webkit-tap-highlight-color:transparent;border-radius:6px;transition:background .3s,outline-color .3s;outline:2px solid transparent;outline-offset:-1px}
.hint .hs{outline-color:#8b6cf0;background:rgba(103,80,164,.16)}
.scrim{position:absolute;left:0;top:0;width:100%;height:100%}
.ov{position:absolute;overflow:hidden}
#bar{position:absolute;left:50%;bottom:16px;transform:translateX(-50%);display:flex;gap:4px;align-items:center;background:#2b2930;color:#e6e0e9;border-radius:32px;padding:6px;box-shadow:0 6px 20px rgba(0,0,0,.4)}
#bar button{border:0;background:transparent;color:inherit;width:44px;height:44px;border-radius:22px;cursor:pointer;padding:0;display:flex;align-items:center;justify-content:center}
#bar button.on{background:#d0bcff;color:#381e72}
#bar button:hover{background:rgba(255,255,255,.08)}
#bar button:disabled{opacity:.35;cursor:default;background:transparent}
#bar select{background:#4a4458;color:#e6e0e9;border:0;border-radius:20px;height:40px;padding:0 12px;font:inherit;font-size:14px;font-weight:500;max-width:38vw;cursor:pointer}
#flow{background:#3b3546}
.always .hs{outline-color:#8b6cf0;background:rgba(103,80,164,.16)}
@media (max-width:520px){#stage{bottom:72px}#view{border-radius:10px}#bar{bottom:10px;padding:4px;gap:2px}#bar button{width:40px;height:40px}#bar select{max-width:34vw;font-size:13px;padding:0 8px}#full{display:none!important}}
</style></head>
<body>
<div id="stage"><div id="view"></div></div>
<div id="bar"><button id="back"><svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 12H5M11 18l-6-6 6-6"/></svg></button><select id="screens"></select><select id="flow" hidden></select><button id="hints"><svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 11V6a3 3 0 0 1 6 0v5"/><path d="M6 13l3-2 9 1v4a5 5 0 0 1-5 5h-1a5 5 0 0 1-4.5-2.8L6 13z"/></svg></button><button id="restart"><svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg></button><button id="full"><svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/></svg></button></div>
<script>
const P=/*DATA*/;
(function(){
const F={};P.frames.forEach(f=>F[f.id]=f);
document.body.style.background=P.bg;
const view=document.getElementById('view'),screensSel=document.getElementById('screens'),backBtn=document.getElementById('back'),flowSel=document.getElementById('flow'),hintsBtn=document.getElementById('hints'),fullBtn=document.getElementById('full');
backBtn.title=P.t.back;document.getElementById('restart').title=P.t.restart;hintsBtn.title=P.t.hints;fullBtn.title=P.t.full;
P.frames.forEach(f=>{const o=document.createElement('option');o.value=f.id;o.textContent=f.name;screensSel.appendChild(o)});
screensSel.onchange=()=>{const id=screensSel.value;if(id!==stack[stack.length-1].id)go(id,{anim:'DISSOLVE',dir:'LEFT',ms:220,ease:'ease-out'});screensSel.blur();};
hintsBtn.onclick=()=>{view.classList.toggle('always');hintsBtn.classList.toggle('on')};
fullBtn.onclick=()=>{if(document.fullscreenElement)document.exitFullscreen();else if(document.documentElement.requestFullscreen)document.documentElement.requestFullscreen();};
if(!document.documentElement.requestFullscreen)fullBtn.style.display='none';
let stack=[],overlays=[],scale=1,curScr=null,timers=[],startId=P.start;
const tall=f=>f.h>f.w*2.4;
function fit(f){const st=document.getElementById('stage');const aw=st.clientWidth-24,ah=st.clientHeight-24;
 const vh=tall(f)?f.w*2.17:f.h;scale=Math.min(aw/f.w,ah/vh,4);view.style.width=(f.w*scale)+'px';view.style.height=(vh*scale)+'px';}
function an(el,k,o){try{return el.animate(k,o)}catch(e){o.easing='ease-out';return el.animate(k,o)}}
function rev(a,d){const o={LEFT:'RIGHT',RIGHT:'LEFT',UP:'DOWN',DOWN:'UP'}[d]||d;
 switch(a){case'MOVE_IN':return['MOVE_OUT',o];case'MOVE_OUT':return['MOVE_IN',o];case'PUSH':return['PUSH',o];case'SLIDE_IN':return['SLIDE_OUT',o];case'SLIDE_OUT':return['SLIDE_IN',o];}return[a,d];}
function screenEl(f){const d=document.createElement('div');d.className='scr';d.style.background=f.bg;
 const w=document.createElement('div');w.className='wrap';w.style.width=(f.w*scale)+'px';w.style.height=(f.h*scale)+'px';
 if(f.mov){const m=document.createElement('video');m.playsInline=true;m.setAttribute('playsinline','');m.preload='auto';m.muted=!(navigator.userActivation&&navigator.userActivation.hasBeenActive);m.poster=f.img;m.src=f.mov;m.loop=f.loop;m.style.objectFit='fill';w.appendChild(m);d.mv=m;
  if(f.st==='SCREEN')film(m);
  if(f.st==='TAP')d.addEventListener('click',e=>{if(!(e.target.classList.contains('hs')&&e.target.style.cursor!=='default'))motion('MOTION_TOGGLE',d)});
  m.onended=()=>{const r=f.own.find(x=>x.t==='MOTION_END');if(r&&d.isConnected)run(r,f,d)};
 }else{const im=new Image();im.src=f.img;im.alt=f.name;w.appendChild(im);}
 const spot=(to,h,x,y)=>{const e=document.createElement('div');e.className='hs';
  e.style.left=((h.x-x)*scale)+'px';e.style.top=((h.y-y)*scale)+'px';e.style.width=(h.w*scale)+'px';e.style.height=(h.h*scale)+'px';bind(e,h,f,d);to.appendChild(e);};
 f.hs.forEach(h=>spot(w,h,0,0));
 f.sc.forEach(c=>{const r=document.createElement('div');r.className='sr';r.style.left=(c.x*scale)+'px';r.style.top=(c.y*scale)+'px';r.style.width=(c.w*scale)+'px';r.style.height=(c.h*scale)+'px';r.style.borderRadius=(c.r*scale)+'px';
  const q=document.createElement('div');q.className='wrap';q.style.width=(c.cw*scale)+'px';q.style.height=(c.ch*scale)+'px';
  const m=new Image();m.src=c.img;m.alt='';q.appendChild(m);c.hs.forEach(h=>spot(q,h,c.x,c.y));r.appendChild(q);w.appendChild(r);
  if(c.over){const v=new Image();v.src=c.over;v.alt='';v.className='over';w.appendChild(v);}
  c.ohs.forEach(h=>spot(w,h,0,0));});
 d.appendChild(w);return d;}
function film(m){const p=m.play();if(p)p.catch(()=>{m.muted=true;const q=m.play();if(q)q.catch(()=>{})});}
function motion(a,scr){const m=scr&&scr.mv;if(!m)return;switch(a){
 case'MOTION_PAUSE':m.pause();break;case'MOTION_BACK':m.pause();m.currentTime=0;break;
 case'MOTION_RESTART':m.currentTime=0;film(m);break;case'MOTION_PLAY':if(m.ended)m.currentTime=0;film(m);break;
 default:if(m.paused||m.ended){if(m.ended)m.currentTime=0;film(m);}else m.pause();}}
function bind(e,h,f,scr){const by=t=>h.i.find(x=>x.t===t);
 const tap=by('TAP'),lp=by('LONG_PRESS'),pr=by('PRESS'),hov=by('HOVER'),me=by('MOUSE_ENTER'),ml=by('MOUSE_LEAVE'),td=by('TOUCH_DOWN'),tu=by('TOUCH_UP'),dr=by('DRAG');
 if(!(tap||lp||pr||td||tu||dr))e.style.cursor='default';
 let down=null,moved=false,longed=false,lpT=null,prDone=null,hovDone=null;
 e.addEventListener('pointerdown',ev=>{down={x:ev.clientX,y:ev.clientY};moved=false;longed=false;
  if(td)run(td,f,scr);if(pr)prDone=run(pr,f,scr);if(lp)lpT=setTimeout(()=>{longed=true;run(lp,f,scr)},500);});
 e.addEventListener('pointermove',ev=>{if(!down||moved)return;if(Math.hypot(ev.clientX-down.x,ev.clientY-down.y)>8){moved=true;clearTimeout(lpT);if(dr)run(dr,f,scr);}});
 e.addEventListener('pointerup',()=>{if(!down)return;down=null;clearTimeout(lpT);if(prDone){undo(prDone);prDone=null}
  if(tu)run(tu,f,scr);if(!moved&&!longed&&tap)run(tap,f,scr);});
 e.addEventListener('pointercancel',()=>{down=null;clearTimeout(lpT);if(prDone){undo(prDone);prDone=null}});
 e.addEventListener('mouseenter',()=>{if(me)run(me,f,scr);if(hov)hovDone=run(hov,f,scr);});
 e.addEventListener('mouseleave',()=>{if(ml)run(ml,f,scr);if(hovDone){undo(hovDone);hovDone=null}});}
function run(r,f,scr){switch(r.a){
 case'NAVIGATE':if(F[r.to])return{went:go(r.to,r)};break;
 case'BACK':back();break;
 case'MOTION_TOGGLE':case'MOTION_PLAY':case'MOTION_PAUSE':case'MOTION_RESTART':case'MOTION_BACK':motion(r.a,scr);break;
 case'OPEN_URL':if(r.url)window.open(/:\/\//.test(r.url)?r.url:'https://'+r.url,'_blank');break;
 case'OPEN_OVERLAY':if(F[r.to]&&!overlays.some(o=>o.f.id===r.to))return{ov:openOv(r.to,r)};break;
 case'SWAP_OVERLAY':if(F[r.to]){const t=overlays[overlays.length-1];if(t)closeOv(t,r.anim==='INSTANT');return{ov:openOv(r.to,r)}}break;
 case'CLOSE_OVERLAY':{const o=overlays.filter(o=>o.f.id===f.id).pop()||overlays[overlays.length-1];if(o)closeOv(o);break;}
 case'SCROLL_TO':if(scr&&r.ty!=null)scr.scrollTo({top:r.ty*scale,behavior:r.anim==='INSTANT'?'auto':'smooth'});break;}
 return null;}
function undo(d){if(!d)return;if(d.went&&stack[stack.length-1]===d.went)back();if(d.ov)closeOv(d.ov);}
function clearTimers(){timers.forEach(clearTimeout);timers=[];}
function afterDelay(v){const f=F[v.id];const r=f.own.find(x=>x.t==='AFTER_DELAY');
 if(r)timers.push(setTimeout(()=>{if(stack[stack.length-1]===v)run(r,f,curScr)},r.delay+(v.via?v.via.ms:0)));}
function update(){const v=stack[stack.length-1];screensSel.value=v.id;backBtn.disabled=stack.length<2&&overlays.length===0;
 try{history.replaceState(null,'','#'+encodeURIComponent(v.id))}catch(e){}}
function go(to,r){closeAll(true);const v={id:to,via:r};const from=stack[stack.length-1];stack.push(v);show(v,r,false);return v;}
function back(){if(overlays.length){closeOv(overlays[overlays.length-1]);return}if(stack.length<2)return;
 const leaving=stack.pop();show(stack[stack.length-1],leaving.via,true);}
function show(v,r,isBack){clearTimers();const f=F[v.id];const old=curScr;
 const oldW=view.clientWidth,oldH=view.clientHeight;fit(f);const nu=screenEl(f);curScr=nu;update();
 let anim=r?r.anim:'INSTANT',dir=r?r.dir:'LEFT';if(isBack&&r){const x=rev(anim,dir);anim=x[0];dir=x[1];}
 if(!old||anim==='INSTANT'){if(old)old.remove();view.appendChild(nu);afterDelay(v);return;}
 const W=Math.max(view.clientWidth,oldW),H=Math.max(view.clientHeight,oldH);const u={LEFT:[-1,0],RIGHT:[1,0],UP:[0,-1],DOWN:[0,1]}[dir]||[-1,0];
 const sx=u[0]*W,sy=u[1]*H,T=(x,y)=>'translate('+x+'px,'+y+'px)';let k;
 switch(anim){
  case'MOVE_IN':k=[null,[{transform:T(-sx,-sy)},{transform:T(0,0)}],1];break;
  case'MOVE_OUT':k=[[{transform:T(0,0)},{transform:T(sx,sy)}],null,0];break;
  case'PUSH':k=[[{transform:T(0,0)},{transform:T(sx,sy)}],[{transform:T(-sx,-sy)},{transform:T(0,0)}],1];break;
  case'SLIDE_IN':k=[[{transform:T(0,0),opacity:1},{transform:T(sx*.3,sy*.3),opacity:.3}],[{transform:T(-sx,-sy)},{transform:T(0,0)}],1];break;
  case'SLIDE_OUT':k=[[{transform:T(0,0)},{transform:T(sx,sy)}],[{transform:T(-sx*.3,-sy*.3),opacity:.3},{transform:T(0,0),opacity:1}],0];break;
  default:k=[[{opacity:1},{opacity:0}],[{opacity:0},{opacity:1}],1];}
 if(k[2])view.appendChild(nu);else view.insertBefore(nu,old);
 const o={duration:r.ms,easing:r.ease,fill:'both'};const as=[];if(k[1])as.push(an(nu,k[1],o));if(k[0])as.push(an(old,k[0],Object.assign({},o)));
 Promise.all(as.map(a=>a.finished.catch(()=>{}))).then(()=>{old.remove();as.forEach(a=>{try{a.cancel()}catch(e){}});});
 afterDelay(v);}
function ovKeys(o,closing){const r=o.r,a=r.anim==='SMART'?'DISSOLVE':r.anim;let dir=r.dir;let m=a;
 if(m==='MOVE_OUT'||m==='SLIDE_OUT'){m='MOVE_IN';dir={LEFT:'RIGHT',RIGHT:'LEFT',UP:'DOWN',DOWN:'UP'}[dir];}
 const W=view.clientWidth,H=view.clientHeight,L=o.el.offsetLeft,Tp=o.el.offsetTop,w=o.el.offsetWidth,h=o.el.offsetHeight;
 if(m==='INSTANT')return null;if(m==='DISSOLVE')return[{opacity:0},{opacity:1}];if(m==='SCALE')return[{opacity:0,transform:'scale(.9)'},{opacity:1,transform:'scale(1)'}];
 const d={LEFT:'translateX('+(W-L)+'px)',RIGHT:'translateX('+(-(L+w))+'px)',UP:'translateY('+(H-Tp)+'px)',DOWN:'translateY('+(-(Tp+h))+'px)'}[dir]||'translateY('+(H-Tp)+'px)';
 return[{transform:d},{transform:'translate(0,0)'}];}
function openOv(id,r){const f=F[id];const s=f.ov;const scrim=document.createElement('div');scrim.className='scrim';scrim.style.background=s.bg;
 const el=document.createElement('div');el.className='ov';el.style.width=(f.w*scale)+'px';el.style.height=(f.h*scale)+'px';
 const bw=view.clientWidth/scale,bh=view.clientHeight/scale;let x=(bw-f.w)/2,y=(bh-f.h)/2;
 switch(s.pos){case'TOP_LEFT':x=0;y=0;break;case'TOP_CENTER':y=0;break;case'TOP_RIGHT':x=bw-f.w;y=0;break;case'BOTTOM_LEFT':x=0;y=bh-f.h;break;case'BOTTOM_CENTER':y=bh-f.h;break;case'BOTTOM_RIGHT':x=bw-f.w;y=bh-f.h;break;case'MANUAL':x=s.x;y=s.y;break;}
 el.style.left=(x*scale)+'px';el.style.top=(y*scale)+'px';const scr=screenEl(f);el.appendChild(scr);
 const o={f,el,scrim,r,scr};scrim.addEventListener('pointerdown',ev=>{ev.stopPropagation();if(s.close)closeOv(o);});
 view.appendChild(scrim);view.appendChild(el);overlays.push(o);update();
 const k=ovKeys(o,false);if(k){const op={duration:r.ms,easing:r.ease,fill:'both'};o.a=an(el,k,op);o.s=an(scrim,[{opacity:0},{opacity:1}],Object.assign({},op,{easing:'linear'}));}
 const ad=f.own.find(x=>x.t==='AFTER_DELAY');if(ad)timers.push(setTimeout(()=>{if(overlays[overlays.length-1]===o)run(ad,f,scr)},ad.delay+r.ms));
 return o;}
function closeOv(o,instant){if(o.closing)return;o.closing=true;overlays=overlays.filter(x=>x!==o);update();
 const done=()=>{o.el.remove();o.scrim.remove();};
 if(instant||!o.a){done();return;}
 [o.a,o.s].forEach(a=>{if(a){a.reverse();}});o.a.finished.then(done,done);}
function closeAll(i){overlays.slice().forEach(o=>closeOv(o,i));}
function restart(id){closeAll(true);clearTimers();startId=id||startId;stack=[{id:startId,via:null}];if(curScr){curScr.remove();curScr=null;}show(stack[0],null,false);}
backBtn.onclick=()=>back();document.getElementById('restart').onclick=()=>restart();
if(P.flows.length>1){flowSel.hidden=false;P.flows.forEach(fl=>{const op=document.createElement('option');op.value=fl.frame;op.textContent='▶︎ '+fl.name;flowSel.appendChild(op)});flowSel.onchange=()=>restart(flowSel.value);}
view.addEventListener('pointerdown',ev=>{if(!(ev.target.classList&&ev.target.classList.contains('hs'))){view.classList.add('hint');setTimeout(()=>view.classList.remove('hint'),700);}},true);
document.addEventListener('keydown',ev=>{let k=ev.key;if(k===' ')k='Space';else if(k.length===1)k=k.toUpperCase();
 const top=overlays.length?overlays[overlays.length-1].f:F[stack[stack.length-1].id];const r=top.keys.find(x=>x.key===k);
 if(r){ev.preventDefault();run(r,top,overlays.length?overlays[overlays.length-1].scr:curScr);return;}
 if(k==='Escape'||k==='Backspace'||k==='ArrowLeft'){ev.preventDefault();back();}else if(k==='R'&&!ev.ctrlKey&&!ev.metaKey)restart();});
let rt=null;window.addEventListener('resize',()=>{clearTimeout(rt);rt=setTimeout(()=>{closeAll(true);const v=stack[stack.length-1];if(curScr){curScr.remove();curScr=null;}show(v,null,false);},120);});
// A swipe in from the left edge goes back (phones)
let edge=null;view.addEventListener('touchstart',e=>{const t=e.touches[0];const r=view.getBoundingClientRect();edge=(t.clientX-r.left<24)?{x:t.clientX,y:t.clientY}:null},{passive:true});
view.addEventListener('touchend',e=>{if(!edge)return;const t=e.changedTouches[0];const dx=t.clientX-edge.x,dy=Math.abs(t.clientY-edge.y);edge=null;if(dx>70&&dy<dx*.7)back();},{passive:true});
const fromHash=decodeURIComponent((location.hash||'').slice(1));
if(F[fromHash]){stack=[{id:fromHash,via:null}];show(stack[0],null,false);}else restart(P.start);
// Once at the start: show what can be clicked
setTimeout(()=>{view.classList.add('hint');setTimeout(()=>view.classList.remove('hint'),1100)},500);
})();
</script></body></html>
"""
