package com.knightonnatasha.yt

/** สคริปต์ที่สั่งงานหน้าเว็บ รันผ่าน evaluateJavascript ฝ่ายเดียว ไม่เปิดช่องให้เว็บเรียกกลับเข้าแอพ */
object PageScripts {
    private const val PICK = """
        function pick(){
          var a=Array.prototype.slice.call(document.querySelectorAll('video'));
          function s(v){return (v.paused?0:1e8)+(v.muted?0:1e7)+v.clientWidth*v.clientHeight;}
          a.sort(function(x,y){return s(y)-s(x);});
          return a[0]||null;
        }"""

    private fun run(body: String) = "(function(){try{$PICK\n$body}catch(e){return null;}})()"

    /**
     * เมื่อ YouTube แสดงปุ่ม "ข้าม" ขยายปุ่มนั้นให้เต็มจอ ผู้ใช้แตะตรงไหนก็โดน
     * ผู้ใช้เป็นคนกดเอง แอพไม่กดแทน และปุ่มหายไปเองเมื่อ YouTube ซ่อน (จึงห้ามตั้ง display)
     */
    private const val BIG_SKIP = """
        function bigSkip(){
          var b=null;
          document.querySelectorAll('.ytp-skip-ad-button,.ytp-ad-skip-button-modern,.ytp-ad-skip-button').forEach(function(e){
            if(!b&&!e.disabled&&e.getClientRects().length) b=e;});
          if(b&&b.classList.contains('kn-skip')) return true;
          document.querySelectorAll('.kn-skip,.kn-sp').forEach(function(e){e.classList.remove('kn-skip','kn-sp');});
          if(!b) return false;
          if(!document.getElementById('kn-skip-css')){
            var st=document.createElement('style'); st.id='kn-skip-css';
            st.textContent='.kn-sp{transform:none!important;contain:none!important;filter:none!important;perspective:none!important;'+
              'will-change:auto!important;overflow:visible!important;clip-path:none!important;backdrop-filter:none!important;'+
              'container-type:normal!important;opacity:1!important;z-index:2147483647!important}'+
              'html body .kn-skip.kn-skip,html body .kn-skip.kn-skip *{visibility:visible!important}'+ // ต้องชนะกฎซ่อนของโหมดเต็มจอ
              '.kn-skip,.kn-skip *{font-size:12vmin!important;line-height:1.3!important;color:#fff!important}'+
              'html body .kn-skip.kn-skip{position:fixed!important;left:0!important;top:0!important;right:0!important;bottom:0!important;'+
              'width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;'+
              'padding:0!important;border:0!important;border-radius:0!important;transform:none!important;opacity:1!important;'+
              'justify-content:center!important;align-items:center!important;text-align:center!important;pointer-events:auto!important;'+
              'background:rgba(0,0,0,.55)!important;z-index:2147483647!important}';
            (document.head||document.documentElement).appendChild(st);
          }
          b.classList.add('kn-skip');
          for(var p=b.parentElement;p&&p!==document.body;p=p.parentElement) p.classList.add('kn-sp');
          return true;
        }"""

    val STATE = run("""
        $BIG_SKIP
        var skip=false; try{skip=bigSkip();}catch(e){}
        var v=pick(); if(!v) return {has:false,skip:skip};
        var m=navigator.mediaSession&&navigator.mediaSession.metadata;
        var d=isFinite(v.duration)?v.duration:0;
        var mp=document.getElementById('movie_player');
        var cued=location.pathname==='/watch'&&!!mp&&!!mp.getPlayerState&&mp.getPlayerState()===5;
        return {has:!!v.currentSrc,skip:skip,cued:cued,url:location.href,playing:!v.paused&&!v.ended&&!!v.currentSrc,pos:v.currentTime||0,dur:d||0,
          title:(m&&m.title)||document.title||'',artist:(m&&m.artist)||''};""")

    /** สำหรับชุดทดสอบ: เหตุผลที่วิดีโอไม่เดิน */
    val DIAGNOSE = run("""
        var v=pick(), mp=document.getElementById('movie_player');
        var e=document.querySelector('.ytp-error,.playability-status-message,ytm-player-error-message-renderer');
        return {ready:v&&v.readyState,net:v&&v.networkState,err:v&&v.error&&v.error.message,src:v&&String(v.currentSrc).slice(0,30),
          state:mp&&mp.getPlayerState&&mp.getPlayerState(),msg:e&&e.innerText};""")

    /** YouTube อาจเตรียมคลิปไว้โดยแท็กวิดีโอยังว่าง ต้องสั่งผ่านตัวเล่นของเว็บ */
    val PLAY = run("var mp=document.getElementById('movie_player'); " +
        "if(location.pathname==='/watch'&&mp&&mp.playVideo){if(mp.unMute)mp.unMute(); mp.playVideo(); return true;} " +
        "var v=pick(); if(v){v.muted=false; var p=v.play(); if(p&&p.catch)p.catch(function(){});} return !!v;")
    val PAUSE = run("document.querySelectorAll('video,audio').forEach(function(v){v.pause();}); return true;")

    fun seekBy(seconds: Int) = run(
        "var v=pick(); if(v){var e=isFinite(v.duration)?v.duration:1e9; v.currentTime=Math.max(0,Math.min(e,v.currentTime+($seconds)));} return !!v;")

    /** เปลี่ยนรายการ: ตัวเล่น YouTube → ปุ่มของเว็บ → ถ้าไม่มีทั้งคู่ ข้าม 10 วินาที */
    fun track(next: Boolean) = run("""
        var n=$next, mp=document.getElementById('movie_player');
        var hasList=/[?&]list=/.test(location.search);
        if(mp&&location.pathname==='/watch'){
          if(n&&mp.nextVideo){mp.nextVideo(); return 'player';}
          if(!n&&hasList&&mp.previousVideo){mp.previousVideo(); return 'player';}
        }
        var q=n?'.next-button,[aria-label="Next"],[aria-label="Next video"],[aria-label="ถัดไป"],[aria-label="วิดีโอถัดไป"]'
               :'.previous-button,[aria-label="Previous"],[aria-label="Previous video"],[aria-label="ก่อนหน้า"],[aria-label="วิดีโอก่อนหน้า"]';
        var b=document.querySelector(q);
        if(b&&!b.disabled&&b.getAttribute('aria-disabled')!=='true'){b.click(); return 'button';}
        var v=pick(); if(v) v.currentTime=Math.max(0,v.currentTime+(n?10:-10));
        return 'seek';""")

    fun seekTo(seconds: Double) = run("var v=pick(); if(v) v.currentTime=$seconds; return !!v;")

    /** เต็มจอโดยใช้ CSS เพราะ requestFullscreen ต้องมาจากนิ้วแตะในหน้าเว็บเท่านั้น เรียกซ้ำได้ */
    val CINEMA_ON = run("""
        var v=pick(); if(!v||!v.currentSrc) return false; // อย่าบังข้อความแจ้งของเว็บด้วยวิดีโอว่าง
        var st=document.getElementById('kn-cinema');
        if(!st){
          st=document.createElement('style'); st.id='kn-cinema';
          st.textContent='html.kn-on,html.kn-on body{background:#000!important;overflow:hidden!important}'+
            'html.kn-on body *{visibility:hidden!important}'+
            'html.kn-on .kn-p{transform:none!important;contain:none!important;filter:none!important;perspective:none!important;'+
            'will-change:auto!important;overflow:visible!important;clip-path:none!important;backdrop-filter:none!important;container-type:normal!important}'+
            'html.kn-on video.kn-v{visibility:visible!important;position:fixed!important;left:0!important;top:0!important;'+
            'width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;'+
            'transform:none!important;object-fit:contain!important;background:#000!important;z-index:2147483647!important}';
          (document.head||document.documentElement).appendChild(st);
        }
        if(!v.classList.contains('kn-v')){
          document.querySelectorAll('.kn-v,.kn-p').forEach(function(e){e.classList.remove('kn-v','kn-p');});
          v.classList.add('kn-v');
          for(var p=v.parentElement;p&&p!==document.body;p=p.parentElement) p.classList.add('kn-p');
        }
        document.documentElement.classList.add('kn-on');
        return true;""")

    val CINEMA_OFF = run("""
        document.documentElement.classList.remove('kn-on');
        document.querySelectorAll('.kn-v,.kn-p').forEach(function(e){e.classList.remove('kn-v','kn-p');});
        return true;""")

    /** เลื่อนกล่องที่เลื่อนได้ใต้จุดกลางจอ ถ้าไม่มีก็เลื่อนทั้งหน้า หน่วยเป็นพิกเซลจริงของจอรถ */
    fun scroll(dx: Float, dy: Float, smooth: Boolean) = run("""
        var r=window.devicePixelRatio||1, x=($dx)/r, y=($dy)/r;
        var e=document.elementFromPoint(innerWidth/2,innerHeight*0.7), vert=Math.abs(y)>=Math.abs(x);
        while(e&&e!==document.body&&e!==document.documentElement){
          var c=getComputedStyle(e), o=vert?c.overflowY:c.overflowX;
          if((o==='auto'||o==='scroll')&&(vert?e.scrollHeight>e.clientHeight+1:e.scrollWidth>e.clientWidth+1)) break;
          e=e.parentElement;
        }
        var t=(e&&e!==document.body&&e!==document.documentElement)?e:window;
        t.scrollBy({left:x,top:y,behavior:'${if (smooth) "smooth" else "auto"}'}); return true;""")

    /**
     * EQ ผ่าน WebAudio ใช้เฉพาะวิดีโอแบบ blob: (YouTube และเว็บสตรีมส่วนใหญ่)
     * เพราะสื่อข้ามโดเมนที่ไม่มี CORS จะเงียบทันทีเมื่อต่อเข้า WebAudio
     * ไม่ต่อวงจรจนกว่า AudioContext ทำงานจริง เพื่อไม่ให้เสียงหาย
     */
    fun eq(s: EqSettings) = run("""
        var g=[${s.gains.joinToString(",")}], f=[${EqSettings.BANDS.joinToString(",")}], b=${s.boost}, flat=${s.isFlat};
        var v=pick(), K=window.__knEq; if(!v) return false;
        if(!K){
          if(flat) return true;
          var C=window.AudioContext||window.webkitAudioContext; if(!C) return false;
          K=window.__knEq={c:new C(),m:new WeakMap()};
        }
        if(K.c.state!=='running'){K.c.resume(); return false;}
        var n=K.m.get(v);
        if(!n){
          if(flat) return true;
          if(String(v.currentSrc||v.src).indexOf('blob:')!==0) return false;
          n={s:K.c.createMediaElementSource(v),q:[],g:K.c.createGain(),l:K.c.createDynamicsCompressor()};
          n.l.threshold.value=-3; n.l.knee.value=0; n.l.ratio.value=20; n.l.attack.value=0.003; n.l.release.value=0.1;
          var p=n.s;
          f.forEach(function(h){var q=K.c.createBiquadFilter(); q.type='peaking'; q.frequency.value=h; q.Q.value=1.41; p.connect(q); p=q; n.q.push(q);});
          p.connect(n.g); n.g.connect(n.l); n.l.connect(K.c.destination); K.m.set(v,n);
        }
        n.q.forEach(function(q,i){q.gain.value=g[i];});
        n.g.gain.value=Math.pow(10,b/20);
        return true;""")
}
