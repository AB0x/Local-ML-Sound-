"""What can each model do? Speaking models: numbers, dates, mixed Arabic and English. Listening models: the same people with background noise, and quiet."""
import os, sys
src=open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"bench.py")).read().rsplit('{"stt":',1)[0]; exec(compile(src,"bench","exec"))
PH=phonemize_espeak
T_AR={"num":"عندي 25 كتابا و 3 أقلام.","date":"الاجتماع يوم 5 مايو 2027 الساعة 3:30.","mix":"أستخدم برنامج AutoCAD على هاتف Pixel كل يوم."}
T_EN={"num":"I have 25 books and 3 pens, and they cost $45.","date":"The meeting is on May 5, 2027 at 3:30 PM.","abbr":"Dr. Smith works for NASA in the U.S.","mix":"The Arabic word مرحبا means hello."}
def tts():
    j={l: whisper("turbo", l) for l in ("ar","en")}
    vits=lambda n:(lambda: (lambda d: cfg(vits=so.OfflineTtsVitsModelConfig(model=f1(d,"*.onnx"),tokens=f"{d}/tokens.txt")))(bundle("tts",n)))
    kok=lambda n:(lambda: (lambda d: cfg(kokoro=so.OfflineTtsKokoroModelConfig(model=f1(d,"model*.onnx"),voices=f"{d}/voices.bin",tokens=f"{d}/tokens.txt")))(bundle("tts",n)))
    kit=lambda n:(lambda: (lambda d: cfg(kitten=so.OfflineTtsKittenModelConfig(model=f1(d,"model*.onnx"),voices=f"{d}/voices.bin",tokens=f"{d}/tokens.txt")))(bundle("tts",n)))
    def sup():
        d=bundle("tts","sherpa-onnx-supertonic-3-tts-int8-2026-05-11"); return cfg(supertonic=so.OfflineTtsSupertonicModelConfig(duration_predictor=f1(d,"duration*onnx"),text_encoder=f1(d,"text_enc*onnx"),vector_estimator=f1(d,"vector*onnx"),vocoder=f1(d,"vocoder*onnx"),tts_json=f1(d,"tts.json"),unicode_indexer=f1(d,"unicode*"),voice_style=f1(d,"voice*")))
    def pocket():
        d=bundle("tts","sherpa-onnx-pocket-tts-int8-2026-01-26"); return cfg(pocket=so.OfflineTtsPocketModelConfig(lm_flow=f1(d,"lm_flow*"),lm_main=f1(d,"lm_main*"),encoder=f1(d,"encoder*"),decoder=f1(d,"decoder*"),text_conditioner=f1(d,"text_cond*"),vocab_json=f1(d,"vocab*"),token_scores_json=f1(d,"token_scores*")))
    def zipv():
        d=bundle("tts","sherpa-onnx-zipvoice-distill-int8-zh-en-emilia"); get(f"{GH}/vocoder-models/vocos_24khz.onnx","vocos_24khz.onnx"); get(f"{GH}/tts-models/lexicon-en-us.txt","lexicon-en-us.txt")
        return cfg(zipvoice=so.OfflineTtsZipvoiceModelConfig(tokens=f"{d}/tokens.txt",encoder=f1(d,"encoder*"),decoder=f1(d,"decoder*"),lexicon=f"{d}/lexicon.txt,lexicon-en-us.txt",vocoder="vocos_24khz.onnx"))
    M=[("supertonic3",sup,None,"ar en"),("piper-kareem",vits("vits-piper-ar_JO-kareem-medium"),"ar","ar"),("piper-miro",vits("vits-piper-ar_JO-SA_miro_V2-high"),"ar","ar"),("nabra",kok("nabra-82m-arabic-int8"),"ar","ar"),
       ("lessac",vits("vits-piper-en_US-lessac-medium"),"en-us","en"),("ryan",vits("vits-piper-en_US-ryan-high"),"en-us","en"),("kitten-nano",kit("kitten-nano-en-v0_8-int8"),"en-us","en"),("kitten-mini",kit("kitten-mini-en-v0_8"),"en-us","en"),("kokoro",kok("kokoro-int8-multi-lang-v1_0"),"en-us","en"),("pocket",pocket,"REF","en"),("zipvoice",zipv,"REF","en")]
    rw,rsr,rt=fleurs("en_us")[1]; rw=rw/np.abs(rw).max()*.7
    for n,mk,ph,ls in M:
        try:
            t=mk()
            for l in ls.split():
                for k,x in (T_AR if l=="ar" else T_EN).items():
                    g=so.GenerationConfig(); g.sid=0
                    if n=="supertonic3": g.num_steps=8; g.extra["lang"]=l
                    if ph=="REF": g.reference_audio=rw; g.reference_sample_rate=rsr
                    if n=="zipvoice": g.reference_text=rt; g.num_steps=4
                    if ph and ph!="REF": g.phoneme_codepoints=[[ord(c) for c in s] for s in PH(x,ph)]
                    try:
                        a=t.generate("" if ph and ph!="REF" else x,g); w=np.array(a.samples,np.float32); print(f"CAPS|{n}|{l}|{k}|{len(w)/a.sample_rate:.1f}s|{off(j[l],soxr.resample(w,a.sample_rate,16000),16000)}",flush=True)
                    except Exception as e: print(f"CAPS|{n}|{l}|{k}|FAIL {e!r}"[:300],flush=True)
        except Exception as e: print(f"CAPS|{n}|FAIL|{e!r}"[:300],flush=True)
def stt():
    A="sherpa-onnx-"; moon=lambda n:(lambda l:(lambda d: so.OfflineRecognizer.from_moonshine_v2(f1(d,"encoder*"),f1(d,"decoder*"),f"{d}/tokens.txt",num_threads=T))(bundle("asr",A+n)))
    tr=lambda n:(lambda l: trans(bundle("asr",A+n)))
    W=[("moonshine-ar","ar",moon("moonshine-base-ar-quantized-2026-02-27"),off),("moonshine-tiny","en",moon("moonshine-tiny-en-quantized-2026-02-27"),off),("moonshine-base","en",moon("moonshine-base-en-quantized-2026-02-27"),off),("kroko","en",tr("streaming-zipformer-en-kroko-2025-08-06"),onl),
       ("whisper-base","ar en",lambda l: whisper("base",l),off),("whisper-small","ar en",lambda l: whisper("small",l),off),("whisper-turbo","ar en",lambda l: whisper("turbo",l),off),("nemotron","ar en",tr("nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11"),onl),
       ("parakeet","en",lambda l:(lambda d: so.OfflineRecognizer.from_transducer(f1(d,"encoder*onnx"),f1(d,"decoder*onnx"),f1(d,"joiner*onnx"),f"{d}/tokens.txt",num_threads=T,model_type="nemo_transducer"))(bundle("asr",A+"nemo-parakeet-tdt-0.6b-ultra-int8")),off)]
    D={"ar":fleurs("ar_eg",12),"en":fleurs("en_us",12)}; rng=np.random.default_rng(3)
    for n,ls,mk,run in W:
        for l in ls.split():
            try:
                r=mk(l); o=({"ar":"ar-AR","en":"en-US"}[l] if n=="nemotron" else None); out=[]
                for snr in (None,10,0):
                    e=m=0; ex=""
                    for w,sr,ref in D[l]:
                        x=w if snr is None else w+rng.standard_normal(len(w)).astype(np.float32)*np.sqrt((w**2).mean()/10**(snr/10)); h=run(r,x.astype(np.float32),sr,o); a,b=err(ref,h,l=="ar"); e+=a; m+=b; ex=ex or h
                    out.append(f"{'clean' if snr is None else str(snr)+'dB'} {100*e/m:.0f}%"); first=ex if snr is None else first
                q=run(r,(rng.standard_normal(16000*5)*.002).astype(np.float32),16000,o)
                print(f"NOISE|{n}|{l}|{' '.join(out)}|quiet: {q!r}|{first[:150]}",flush=True); del r
            except Exception as e: print(f"NOISE|{n}|{l}|FAIL {e!r}"[:300],flush=True)
{"tts":tts,"stt":stt}[sys.argv[1]]()
