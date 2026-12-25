# Small fonts that draw invented scripts from text in Latin letters.
# usage: gen_fantasy.py <output directory/> <directory containing these repositories>
#   kr: https://github.com/kreativekorp/open-relay
#   kreativekorp_charset: https://github.com/kreativekorp/charset
#   Tosche_Alcarin-Tengwar: https://github.com/Tosche/Alcarin-Tengwar
import os, re, sys
from fontTools.ttLib import TTFont
from fontTools import subset
from fontTools.feaLib.builder import addOpenTypeFeaturesFromString
W=sys.argv[2]+'/'; OUT=sys.argv[1]
F=W+'kr/FairfaxHD/FairfaxHD-NoCJK-SameName.ttf'; C=W+'kr/Constructium/Constructium.ttf'; A=W+'Tosche_Alcarin-Tengwar/Fonts Static/AlcarinTengwar-Regular.ttf'
def names(f):
    d={}
    for l in open(W+'kreativekorp_charset/puadata/fragments/'+f+'.txt',encoding='utf-8'):
        p=l.split(';')
        if len(p)>3: d[p[1]]=int(p[0],16)
    return d
def make(src,out,name,m,fold=True,fea='',copy=''):
    f=TTFont(src); cm=f.getBestCmap()
    miss=[k for k,v in m.items() for v in ([v] if isinstance(v,int) else v) if v not in cm]
    if miss: print(name,'missing',miss)
    m={k:v for k,v in m.items() if (v if isinstance(v,int) else v[0]) in cm}
    keep={v for x in m.values() for v in([x] if isinstance(x,int) else x)}|{int(x,16) for x in re.findall(r'\bu([0-9A-F]{4,6})\b',fea)}
    o=subset.Options(); o.layout_features=[]; o.drop_tables+=['GSUB','GPOS','GDEF','FFTM','DSIG','kern','STAT','MVAR','avar','fvar','gvar','HVAR']; o.hinting=False; o.glyph_names=True; o.notdef_outline=True; o.name_IDs=['*']
    s=subset.Subsetter(o); s.populate(unicodes=keep|{0x20}); s.subset(f)
    cm=f.getBestCmap(); gn=lambda u:cm[u]
    # Letters that only exist in combinations still need a glyph
    lat={}; ligs=[]
    for k,v in m.items():
        if len(k)==1: lat[ord(k)]=gn(v if isinstance(v,int) else v[0])
        else: ligs.append((k,gn(v)))
        if len(k)==1 and fold and k.isalpha(): lat[ord(k.upper())]=lat[ord(k)]
    lat[0x20]=cm.get(0x20); 
    blank=lat[0x20]
    # One glyph per letter, so that ligatures know which letter was typed
    order=list(f.getGlyphOrder()); glyf=f['glyf']; hmtx=f['hmtx']; uniq={}
    letters=set(lat)|{ord(c) for k,_ in ligs for c in k}
    if fold: letters={ord(chr(c).lower()) for c in letters}
    import copy as cp
    for c in sorted(letters):
        if c==0x20: continue
        n='L%04X'%c; src_=lat.get(c) or '.notdef'
        glyf.glyphs[n]=cp.deepcopy(glyf[src_]); hmtx.metrics[n]=hmtx.metrics[src_]; order.append(n); uniq[c]=n
    f.setGlyphOrder(order); glyf.glyphOrder=order; f['maxp'].numGlyphs=len(order)
    cmap={0x20:blank,0xA0:blank}
    for c,n in uniq.items():
        cmap[c]=n
        if fold and chr(c).isalpha(): cmap[ord(chr(c).upper())]=n
    for t in f['cmap'].tables: t.cmap=dict(cmap) if t.format!=0 else {}
    f['cmap'].tables=[t for t in f['cmap'].tables if t.isUnicode()]
    if ligs:
        ligs.sort(key=lambda x:-len(x[0]))
        fea+='\nfeature ccmp {\n'+''.join('  sub %s by %s;\n'%(' '.join(uniq[ord(c)] for c in k),n) for k,n in ligs)+'} ccmp;\n'
    if fea:
        fea=re.sub(r'\bu([0-9A-F]{4,6})\b',lambda x:gn(int(x[1],16)),fea); fea=re.sub(r"\[(.)\]",lambda x:uniq[ord(x[1])],fea)
        addOpenTypeFeaturesFromString(f,fea)
    nt=f['name']; nt.names=[]
    for i,v in {0:copy,1:name,2:'Regular',3:name+' for Unexpected Keyboard',4:name,6:name.replace(' ',''),13:'This Font Software is licensed under the SIL Open Font License, Version 1.1.',14:'https://openfontlicense.org'}.items():
        nt.setName(v,i,3,1,0x409)
    f['post'].formatType=3.0
    f.save(OUT+out); print(name,os.path.getsize(OUT+out))
KC='Copyright (c) 2017-2020 Kreative Software. Letters rearranged from Fairfax HD.'
def table(f,pre,al,digits=None,punct={}):
    n=names(f); m={}
    for k,v in al.items(): m[k]=n[pre+v]
    if digits:
        for i,w in enumerate('ZERO ONE TWO THREE FOUR FIVE SIX SEVEN EIGHT NINE'.split()): m[str(i)]=n[digits+w]
    for k,v in punct.items(): m[k]=n[v]
    return m
def low(s): return {x.lower():x for x in s.split()}
P='STANDARD GALACTIC '
make(F,'StandardGalactic.ttf','Galactic Letters',table('sga',P+'LETTER ',low('A B C D E F G H I J K L M N O P Q R S T U V W X Y Z'),punct={'.':P+'FULL STOP','"':P+'LEFT QUOTATION MARK'}),copy=KC)
d=low('V B T S SH J G Y K KH AH I F P EE AY R M TH DH D H O OY CH W U OO TS L A Z N'); d['e']='EH'; d['c']='K'; d['q']='K'; d['x']='KH'
make(F,'Dni.ttf','Cavern Letters',table('dni','DNI LETTER ',d,'DNI NUMBER ',{"'":'DNI APOSTROPHE','.':'DNI FULL STOP','-':'DNI HYPHEN'}),copy=KC)
d=low('P B M F V U T D N S Z E CH J NY SH ZH I L O K G NG H R A'); d.update(c='K',q='K',w='U',y='I',x='S')
make(F,'Gargoyle.ttf','Gargoyle Letters',table('gargoyle','GARGOYLE LETTER ',d,punct={',':'GARGOYLE COMMA','.':'GARGOYLE FULL STOP'}),copy=KC)
kl='a b ch D e gh H I j l m n ng o p q Q r S t tlh u v w y \''.split(); m={k:0xF8D0+i for i,k in enumerate(kl)}
m.update({x.lower():m[x] for x in 'DHIS'}); m.update({x.upper():m[x] for x in 'abejlmnoprtuvwy'}); m.update({str(i):0xF8F0+i for i in range(10)}); m.update({',':0xF8FD,'.':0xF8FE,'k':m['q'],'K':m['Q'],'f':m['v'],'F':m['v'],'g':m['gh'],'c':m['ch'],'z':m['S'],'x':m['H'],'G':m['gh'],'C':m['ch'],'Z':m['S'],'X':m['H'],'Ch':m['ch'],'tlH':m['tlh']})
make(F,'Klingon.ttf','Warrior Letters',m,fold=False,copy=KC)
c=low('P B F V HW M T D TH DH N CH J SH ZH K G KH GH KW GW R RH L LH NG S Z ND I U UU W E EE A AA O OO OE H Y AI AU EA'); c.update(c='K',q='K')
c['x']='K'
make(C,'Cirth.ttf','Dwarf Runes',table('cirth-2001','CIRTH LETTER ',c,punct={'.':'CIRTH SEPARATOR DOUBLE DOT',',':'CIRTH SEPARATOR SINGLE DOT','&':'CIRTH AMPERSAND'}),copy='Copyright (c) 2008-2020 Kreative Software; Gentium Copyright (c) SIL International. Letters rearranged from Constructium.')
T=names('tengwar-2001'); t=lambda n:T['TENGWAR '+n]
tw={'t':'TINCO','p':'PARMA','ch':'CALMA','k':'QUESSE','c':'QUESSE','q':'QUESSE','ck':'QUESSE','d':'ANDO','b':'UMBAR','j':'ANGA','g':'UNGWE','th':'THUULE','f':'FORMEN','ph':'FORMEN','sh':'HARMA','kh':'HWESTA','dh':'ANTO','v':'AMPA','zh':'ANCA','gh':'UNQUE','n':'NUUMEN','m':'MALTA','ng':'NWALME','r':'ROOMEN','rd':'ARDA','l':'LAMBE','ld':'ALDA','s':'SILME','z':'AARE','x':'AARE NUQUERNA','h':'HYARMEN','wh':'HWESTA SINDARINWA','w':'VALA','y':'SILME NUQUERNA','a':'REVERSED OSSE','e':'YANTA','i':'SHORT CARRIER','o':'ANNA','u':'UURE'}
m={k:t('LETTER '+v) for k,v in tw.items()}; m.update({str(i):t('DIGIT '+w) for i,w in enumerate('ZERO ONE TWO THREE FOUR FIVE SIX SEVEN EIGHT NINE'.split())}); m.update({',':t('PUSTA'),'.':t('DOUBLE PUSTA'),'!':t('EXCLAMATION MARK'),'?':t('QUESTION MARK')})
make(A,'Tengwar.ttf','Elvish Letters',m,copy='Copyright (c) 1 January 2022, Toshi Omagari (https://tosche.net). Letters rearranged from Alcarin Tengwar.')
v={x.lower():x for x in 'I N J R M E B D S G A U O Y L V X Q Z F P K T'.split()}
vm={k:names('voynich')['VOYNICH LETTER '+x] for k,x in v.items()}; vm['c']=0xFF40C; vm['h']=0xFF40F
make(F,'Voynich.ttf','Voynich EVA',vm,fea="feature calt {\n  sub [s]' [h] by uFF40D;\n  sub [c] [k]' [h] by uFF42A;\n  sub [c] [t]' [h] by uFF42B;\n  sub [c] [p]' [h] by uFF429;\n  sub [c] [f]' [h] by uFF428;\n} calt;\n",copy=KC)
