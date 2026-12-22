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
            while (list.size > 40) list.removeAt(0)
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
            // Diagnóstico com host+extensão: mostra o que foi recusado
            // sem vazar a URL inteira com token.
            val host = u.substringAfter("://").substringBefore('/').take(40)
            val ext = u.substringBefore('?').substringAfterLast('.', "").take(5)
            // Só registra recusa de mídia: imagem/css/fonte é ruído e
            // empurrava as camadas importantes para fora do diagnóstico.
            if (ext in setOf("m3u8", "mpd", "mp4", "webm", "mkv", "ts", "m4s", "vtt", "srt")) {
                noteLayer(pageUrl, "recusado $source: $host .$ext")
            }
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

    fun candidates(pageUrl: String, sinceMs: Long = 0L): List<Found> {
        val now = System.currentTimeMillis()
        val all = byPage.values.flatMap { list ->
            synchronized(list) { list.filter { now - it.atMs <= TTL_MS } }
        }
        val samePage = all.filter { pageKey(it.pageUrl) == pageKey(pageUrl) }
        // Outra página só entra se foi vista nesta resolução (sinceMs):
        // candidato velho de outra aba não pode abrir o vídeo errado.
        val related = if (sinceMs > 0L) all.filter { it.atMs >= sinceMs } else emptyList()
        return (samePage.ifEmpty { related })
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
        // Manifesto (.m3u8/.mpd) nunca é recusado por padrão de anúncio:
        // servidor de episódio costuma hospedar em caminho com "ads" e
        // recusar o manifesto mata a resolução inteira.
        val manifest = path.endsWith(".m3u8") || path.endsWith(".mpd")
        if (!manifest && Regex("(analytics|tracking|tracker|doubleclick|googlesyndication|adservice|/ads?/|advert|banner|popunder|vast|vpaid)").containsMatchIn(low)) return true
        if (!manifest && Regex("[/_-](preview|trailer|sample|teaser|thumb|poster)([/_.-]|$)").containsMatchIn(path)) return true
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
 var seenRep={},seenRepN=0;
 function rep(u,src){try{if(!u)return;u=new URL(String(u),location.href).href;
   if(!/^https?:/i.test(u))return;
   var k=u+'|'+location.href;if(seenRep[k])return;seenRep[k]=1;
   if(++seenRepN>600){seenRep={};seenRepN=0;}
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
 var scanTimer=0;
 function scheduleScan(){if(scanTimer)return;
   scanTimer=setTimeout(function(){scanTimer=0;scanDoc(document,0);},1500);}
 try{new MutationObserver(scheduleScan).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src','data-src','data-hls','data-mp4']});}catch(e){}
 setTimeout(function(){scanDoc(document,0);},800);
 setTimeout(function(){scanDoc(document,0);},2500);
})();"""

    const val AUTOPLAY_JS = """(function(){
 function bad(t){return /(anuncio|anúncio|\bads?\b|aposta|bet|casino|premio|prêmio|\bvip\b|download|baixar|login|entrar|cadastro)/.test(t);}
 function visible(el){try{var r=el.getBoundingClientRect();var st=getComputedStyle(el);
   return r.width>20&&r.height>14&&st.display!=='none'&&st.visibility!=='hidden';}catch(e){return false;}}
 function score(el){var t=((el.textContent||'')+' '+(el.className||'')+' '+(el.id||'')+' '+(el.getAttribute&&el.getAttribute('aria-label')||'')).toLowerCase();
   if(bad(t))return -1;
   if(/(servidor|server)[^0-9]{0,3}0?1\b/.test(t))return 120;
   if(/legendado|dublado/.test(t))return 95;
   if(/assistir agora|assistir|reproduzir|watch now/.test(t))return 85;
   if(/(ytp-large-play|vjs-big-play|jw-icon-display|plyr__control--overlaid|big-play|play-button|btn-play|player-play)/.test(t))return 100;
   if(/servidor|server/.test(t))return 65;
   if(/^\s*play\s*$/.test((el.textContent||'').toLowerCase()))return 55;
   return 0;}
 function act(doc){try{
   var els=[].slice.call(doc.querySelectorAll('button,a,[role=button],[class*=server],[class*=servidor],[id*=server],[id*=servidor],[class*=play]'));
   els=els.filter(function(el){return visible(el)&&score(el)>=55&&!(el.dataset&&el.dataset.hyperClicked);});
   els.sort(function(a,b){return score(b)-score(a);});
   for(var i=0;i<els.length&&i<3;i++){try{if(els[i].dataset)els[i].dataset.hyperClicked='1';els[i].click();}catch(e){}}
   doc.querySelectorAll('video').forEach(function(v){try{v.muted=true;v.playsInline=true;var p=v.play();if(p&&p.catch)p.catch(function(){});}catch(e){}
     // Player que so carrega o stream apos clique no palco (ex.: embed
     // com capa): clica no video e nas camadas logo acima dele.
     try{if(!v.dataset.hyperStage){v.dataset.hyperStage='1';v.click();
       var up=v.parentElement;for(var k=0;k<2&&up;k++){try{up.click();}catch(e){}up=up.parentElement;}}}catch(e){}});
   doc.querySelectorAll('iframe').forEach(function(f){try{if(f.contentDocument)act(f.contentDocument);}catch(e){}});
 }catch(e){}}
 act(document);
})();"""

    // Links de episódio numa página de lista: o resolvedor parte daqui,
    // não só da página do episódio já aberta.
    const val EPISODE_JS = """(function(){
 try{
  function norm(x){return (x||'').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/[^a-z0-9]+/g,' ').trim();}
  function slug(x){return norm(x).replace(/\s+/g,'-');}
  var pageSlug=slug(decodeURIComponent(location.pathname).replace(/\/(episodios?|episodes?|anime|assistir|online)\/?/g,' '));
  var titleSlug=slug(document.title.replace(/episodio.*$/i,'').replace(/\|.*$/,''));
  var stop={episodio:1,episodios:1,episode:1,online:1,assistir:1,anime:1,legendado:1,dublado:1,completo:1,hd:1};
  var keys={};
  (pageSlug+'-'+titleSlug).split('-').forEach(function(w){if(w.length>=3&&!stop[w]&&!/^\d+$/.test(w))keys[w]=1;});
  var keyList=Object.keys(keys);
  var out=[],seen={};
  var els=document.querySelectorAll('a[href],[data-href],[data-url]');
  for(var i=0;i<els.length;i++){var el=els[i];
   var href=el.href||el.getAttribute('data-href')||el.getAttribute('data-url')||'';
   if(!/^https?:/i.test(href))continue;
   var clean=href.split('#')[0];
   if(clean===location.href.split('#')[0]||seen[clean])continue;
   var text=((el.textContent||'')+' '+(el.getAttribute('title')||'')).replace(/\s+/g,' ').trim();
   var hay=(text+' '+clean).toLowerCase();
   var m=hay.match(/(?:episodio|episódio|episode|capitulo|capítulo|ep)[^0-9]{0,4}(\d{1,4})/);
   if(!m)continue;
   if(/(login|entrar|registr|sign|download|baixar|anuncio|ads)/.test(hay))continue;
   var zone=el.closest('aside,footer,nav,[class*=recommend],[class*=recomend],[class*=related],[class*=relacion],[class*=sidebar],[class*=lateral],[id*=recommend],[id*=related],[id*=sidebar]');
   var linkSlug=slug(decodeURIComponent(clean));
   var hits=0;keyList.forEach(function(w){if(linkSlug.indexOf(w)>=0)hits++;});
   var need=keyList.length>=3?2:1;
   if(keyList.length&&hits<need)continue;
   if(zone&&hits<Math.max(need,2))continue;
   seen[clean]=1;
   out.push({u:clean,t:text.slice(0,80),n:parseInt(m[1],10)});
  }
  out.sort(function(a,b){return a.n-b.n;});
  return JSON.stringify(out.slice(0,2000));
 }catch(e){return '[]';}
})();"""
}
