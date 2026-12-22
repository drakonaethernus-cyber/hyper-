/*
 * Copyright © 2026 Hyper contributors
 * Mozilla Public License, v. 2.0. See LICENSE.
 */
package com.cryndal.browser.media

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Caçador moderno: ranking, cache curto e diagnóstico sanitizado. */
object VideoHunter {
    data class Found(
        val url: String,
        val kind: String,
        val source: String,
        val pageUrl: String,
        val atMs: Long = System.currentTimeMillis(),
        val score: Int = score(url, kind, source)
    )

    private const val TTL_MS = 90_000L
    private val byPage = ConcurrentHashMap<String, MutableList<Found>>()
    private val layers = ConcurrentHashMap<String, MutableList<String>>()
    @Volatile var drmDetected: Boolean = false
        private set

    fun noteLayer(pageUrl: String, layer: String) {
        val key = pageKey(pageUrl)
        val list = layers.getOrPut(key) { mutableListOf() }
        synchronized(list) {
            val clean = layer.take(120)
            if (clean !in list) list += clean
            while (list.size > 24) list.removeAt(0)
        }
    }

    fun noteDrm(pageUrl: String) {
        drmDetected = true
        noteLayer(pageUrl, "DRM detectado: reprodução só na página")
    }

    fun record(url: String?, source: String, pageUrl: String): Found? {
        val u = url?.substringBefore('#')?.trim().orEmpty()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return null
        if (isRejected(u)) {
            noteLayer(pageUrl, "recusado ${source}: segmento/anúncio/legenda")
            return null
        }
        val kind = MediaFinder.classifyUrl(u) ?: return null
        if (kind != "stream" && kind != "video") return null
        val found = Found(u, kind, source, pageUrl)
        val key = pageKey(pageUrl)
        val list = byPage.getOrPut(key) { mutableListOf() }
        synchronized(list) {
            list.removeAll { it.url == u || System.currentTimeMillis() - it.atMs > TTL_MS }
            list += found
            while (list.size > 60) list.removeAt(0)
        }
        noteLayer(pageUrl, "$source achou $kind")
        return found
    }

    fun candidates(pageUrl: String): List<Found> {
        val now = System.currentTimeMillis()
        val all = byPage.values.flatMap { list ->
            synchronized(list) { list.filter { now - it.atMs <= TTL_MS } }
        }
        val samePage = all.filter { pageKey(it.pageUrl) == pageKey(pageUrl) }
        return (samePage.ifEmpty { all })
            .distinctBy { it.url }
            .sortedWith(compareByDescending<Found> { it.score }.thenByDescending { it.atMs })
    }

    fun diagnostic(pageUrl: String): String {
        val c = candidates(pageUrl)
        val ls = layers[pageKey(pageUrl)]?.let { synchronized(it) { it.toList() } }.orEmpty()
        return buildString {
            append("camadas=").append(ls.joinToString(" > ").ifBlank { "nenhuma" })
            append("; candidatos=").append(c.size)
            append("; melhor=").append(c.firstOrNull()?.let { "${it.kind}/${it.source}/${it.score}" } ?: "nenhum")
            append("; drm=").append(drmDetected)
        }
    }

    fun isRejected(url: String): Boolean {
        val low = url.lowercase(Locale.US)
        val path = low.substringBefore('?')
        if (Regex("\\.(ts|m4s|cmfv|cmfa|vtt|srt|ass|jpg|jpeg|png|webp|gif|js|css|json)$").containsMatchIn(path)) return true
        if (Regex("(analytics|tracking|tracker|doubleclick|googlesyndication|adservice|/ads?/|advert|banner|popunder|vast|vpaid)").containsMatchIn(low)) return true
        if (Regex("[/_-](preview|trailer|sample|teaser|thumb|poster)([/_.-]|$)").containsMatchIn(path)) return true
        if (Regex("[/_-](audio|sound|subtitle|subtitles|caption|captions|legenda|legendas)([/_.-]|$)").containsMatchIn(path) &&
            !path.endsWith(".mp4")
        ) return true
        return false
    }

    fun score(url: String, kind: String, source: String): Int {
        val low = url.lowercase(Locale.US)
        val path = low.substringBefore('?')
        var s = if (kind == "stream") 500 else 300
        if (Regex("(?:^|/)(master|main|manifest)(?:[._/-]|$)").containsMatchIn(path)) s += 180
        if (Regex("(?:^|[/_-])(abr|auto|multi|all)(?:[._/-]|$)").containsMatchIn(path)) s += 70
        if (path.endsWith(".mpd")) s += 50
        if (Regex("(chunklist|level_\\d|variant|index-v\\d|media-\\d|prog_index)").containsMatchIn(low)) s -= 130
        val quality = listOf(2160, 1440, 1080, 720, 540, 480, 360, 240, 144)
            .firstOrNull { Regex("(?:^|[^\\d])$it(?:p|[^\\d]|$)").containsMatchIn(low) } ?: 0
        s += quality / 4
        if (quality in 1..360 && kind == "stream") s -= 60
        s += when (source) {
            "rede" -> 90
            "fetch", "xhr" -> 80
            "mediasource" -> 70
            "dom", "iframe" -> 45
            "performance" -> 35
            "script" -> 20
            else -> 10
        }
        s -= path.count { it == '/' } * 2
        return s
    }

    private fun pageKey(url: String): String = url.substringBefore('#').substringBefore('?').lowercase(Locale.US)

    const val HOOK_JS = """(function(){
 if(window.__hyperHunter)return;window.__hyperHunter=1;
 function rep(u,src){try{if(!u)return;u=new URL(String(u),location.href).href;
   if(!/^https?:/i.test(u))return;
   if(window.BBPlayer&&window.BBPlayer.report)window.BBPlayer.report(u,src||'dom',location.href);}catch(e){}}
 function scanText(t,src){try{var m=String(t||'').match(/https?:\/\/[^\"'\s<>\\]+/gi)||[];
   for(var i=0;i<m.length&&i<80;i++)rep(m[i].replace(/\\\//g,'/'),src);}catch(e){}}
 function scanDoc(doc,depth){try{
   doc.querySelectorAll('video,audio,source,track,iframe,[data-src],[data-hls],[data-mp4],[data-video-src],[data-url]').forEach(function(el){
     ['currentSrc','src','data-src','data-hls','data-mp4','data-video-src','data-url'].forEach(function(a){
       try{rep(el[a]||el.getAttribute&&el.getAttribute(a),el.tagName==='IFRAME'?'iframe':'dom');}catch(e){}});
   });
   doc.querySelectorAll('script').forEach(function(el){scanText(el.textContent,'script');});
   if(depth<3)doc.querySelectorAll('iframe').forEach(function(f){try{if(f.contentDocument)scanDoc(f.contentDocument,depth+1);}catch(e){rep(f.src,'iframe');}});
 }catch(e){}}
 try{var of=window.fetch;if(of&&!of.__hyper){var nf=function(input,init){
   try{rep(typeof input==='string'?input:(input&&input.url),'fetch');}catch(e){}
   return of.apply(this,arguments).then(function(r){
     try{var ct=(r.headers&&r.headers.get('content-type'))||'';
       if(/json|text|mpegurl|dash/i.test(ct)&&r.clone){r.clone().text().then(function(t){if(t&&t.length<300000)scanText(t,'fetch');}).catch(function(){});}}catch(e){}
     return r;});};nf.__hyper=1;window.fetch=nf;}}catch(e){}
 try{var oo=XMLHttpRequest.prototype.open,os=XMLHttpRequest.prototype.send;
   XMLHttpRequest.prototype.open=function(m,u){this.__hyperUrl=u;rep(u,'xhr');return oo.apply(this,arguments);};
   XMLHttpRequest.prototype.send=function(){var x=this;
     try{x.addEventListener('load',function(){try{if(x.responseText&&x.responseText.length<300000)scanText(x.responseText,'xhr');}catch(e){}});}catch(e){}
     return os.apply(this,arguments);};}catch(e){}
 try{if(window.MediaSource&&MediaSource.prototype.addSourceBuffer){
   var oa=MediaSource.prototype.addSourceBuffer;
   MediaSource.prototype.addSourceBuffer=function(mime){
     try{if(window.BBPlayer&&window.BBPlayer.report)window.BBPlayer.report(location.href,'mediasource:'+String(mime||''),location.href);}catch(e){}
     return oa.apply(this,arguments);};}}catch(e){}
 try{var oc=URL.createObjectURL;URL.createObjectURL=function(o){
   var u=oc.apply(this,arguments);
   try{if(o&&/video|mpegurl|dash/i.test(o.type||'')&&window.BBPlayer)window.BBPlayer.report(location.href,'blob:'+(o.type||''),location.href);}catch(e){}
   return u;};}catch(e){}
 try{if(navigator.requestMediaKeySystemAccess){var ork=navigator.requestMediaKeySystemAccess.bind(navigator);
   navigator.requestMediaKeySystemAccess=function(){try{if(window.BBPlayer&&window.BBPlayer.drm)window.BBPlayer.drm(location.href);}catch(e){}
     return ork.apply(null,arguments);};}}catch(e){}
 try{new PerformanceObserver(function(list){list.getEntries().forEach(function(en){rep(en.name,'performance');});})
   .observe({entryTypes:['resource']});}catch(e){}
 scanDoc(document,0);
 try{new MutationObserver(function(){scanDoc(document,0);}).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src','data-src','data-hls','data-mp4']});}catch(e){}
 setTimeout(function(){scanDoc(document,0);},800);
 setTimeout(function(){scanDoc(document,0);},2500);
})();"""

    const val AUTOPLAY_JS = """(function(){
 try{
  var words=['servidor 01','server 01','servidor 1','server 1','assistir','play','reproduzir','watch now'];
  var els=[].slice.call(document.querySelectorAll('button,a,[role=button],.play,.server,.servidor,[class*=server],[class*=servidor],[id*=server],[id*=servidor]'));
  els.sort(function(a,b){
    function sc(el){var t=((el.textContent||'')+' '+(el.className||'')+' '+(el.id||'')).toLowerCase();
      for(var i=0;i<words.length;i++)if(t.indexOf(words[i])>=0)return 100-i;return 0;}
    return sc(b)-sc(a);});
  for(var i=0;i<els.length&&i<4;i++){try{els[i].click();}catch(e){}}
  document.querySelectorAll('video').forEach(function(v){try{v.muted=true;v.playsInline=true;var p=v.play();if(p&&p.catch)p.catch(function(){});}catch(e){}});
  document.querySelectorAll('iframe').forEach(function(f){try{
    var d=f.contentDocument;if(d)d.querySelectorAll('video').forEach(function(v){try{v.muted=true;var p=v.play();if(p&&p.catch)p.catch(function(){});}catch(e){}});
  }catch(e){}});
 }catch(e){}
})();"""
}
