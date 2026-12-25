# Builds assets/signs.txt and assets/kanji.txt for the sign picker. Needs the
# npm package 'kanji-inspector' and the repository 'pinyin-data' in the current
# directory, see README.md.
import unicodedata as U, sqlite3, re, sys
OUT='assets/'
name=lambda c:U.name(chr(c),'')
R=lambda *rs:[c for a,b in rs for c in range(a,b+1) if name(c)]
def cu(n): return U.lookup('CUNEIFORM SIGN '+n)
KW={cu(k):v for k,v in {'AN':'god heaven sky dingir','LUGAL':'king','E2':'house temple','KUR':'land mountain','KI':'earth place','LU2':'man person','SAL':'woman munus','URU':'city','GISH':'wood tree','A':'water','UD':'sun day utu','KA':'mouth','IGI':'eye','SHU':'hand','GUD':'ox bull','LU':'sheep udu','GAL':'big great','TUR':'child small dumu','NIN':'lady queen','EN':'lord','KU3':'silver holy','SAG':'head','SHE':'barley grain','GI':'reed','DU':'foot go','GAR':'bread food','UR':'dog','HA':'fish','HU':'bird mushen','EZEN':'festival','DUB':'tablet','NAM':'fate','ME':'divine power','TI':'life arrow rib','MU':'name year','ZI':'breath soul','AB':'sea','IM':'clay wind storm','EDIN':'steppe desert','GAN2':'field','KAL':'strong','BAD':'wall fortress dead','KASKAL':'road journey','MUSH':'snake','PIRIG':'lion','SHUBUR':'pig servant','GIR2':'dagger knife','DISH':'one','MIN':'two'}.items()}
def hg(c):
    m=re.match(r'([A-Z]+)(\d+)([A-Z]*)$',c); return U.lookup('EGYPTIAN HIEROGLYPH %s%03d%s'%(m[1],int(m[2]),m[3]))
HK='''A1 man person|A2 speak eat|A40 god|A42 king pharaoh|B1 woman|C1 god ra sun|C2 god ra horus|C6 anubis jackal|C10 maat truth goddess|C11 heh million infinity|D1 head|D2 face|D4 eye see|D10 eye of horus wedjat udjat|D21 mouth r|D28 ka soul arms|D34 fight war|D36 arm ayin|D46 hand d|D50 finger ten thousand|D54 legs walk go|D58 foot b leg|E1 bull ox|E6 horse|E13 cat|E17 jackal|E20 set seth animal|E23 lion l|E25 hippopotamus|E26 elephant|E27 giraffe|E34 hare rabbit wn|F4 lion front|F13 horns|F31 skins ms birth|F34 heart|F35 nefer beautiful good|G1 vulture aleph a|G5 falcon horus|G7 falcon god|G14 vulture mother mut|G17 owl m|G25 ibis akh spirit|G26 ibis thoth|G29 stork ba soul|G36 swallow great|G38 goose|G39 duck son sa|G43 chick quail w|G53 ba human bird soul|I1 lizard many|I3 crocodile|I6 egypt black kemet|I8 tadpole hundred thousand|I9 viper snake f|I10 cobra snake dj|I12 uraeus cobra goddess|K1 fish|L1 scarab beetle khepri become|L2 bee honey king|L7 scorpion|M1 tree|M12 lotus thousand|M17 reed i|M23 sedge king plant|N1 sky heaven|N5 sun ra day|N8 sunshine rays|N11 moon|N14 star|N16 land earth|N25 desert mountain foreign|N28 sunrise crown|N35 water n|N35A water waves|N37 pool sh|O1 house per|O4 courtyard h|O24 pyramid|O25 obelisk|O49 city town|P1 boat ship|P5 sail wind|Q1 throne isis seat|Q3 stool p|R4 offering peace hotep|R8 god netjer flag|R11 djed stability pillar|S1 white crown|S3 red crown|S5 double crown pschent|S29 cloth s|S34 ankh life|S38 crook scepter|S40 was scepter power|S42 scepter power|S45 flail|T14 throwing stick|T28 butcher block|U6 hoe love mer|U7 hoe love|V1 rope hundred|V10 cartouche round name|V11 cartouche name|V28 wick h|V30 basket lord all neb|V31 basket k|W11 jar stand g|X1 bread t|X8 give bread|Y3 scribe write palette|Y5 game board senet mn|Z1 stroke one|Z2 three plural|V20 ten'''
for e in HK.split('|'):
    a,b=e.split(' ',1); KW[hg(a)]=b
CAT={'A':'men and occupations','B':'women','C':'gods goddesses','D':'body parts human','E':'animals mammals','F':'parts of animals','G':'birds','H':'parts of birds feathers','I':'reptiles amphibians snakes','K':'fish','L':'insects invertebrates','M':'plants trees flowers','N':'sky earth water nature','NL':'nome lower egypt','NU':'nome upper egypt','O':'buildings','P':'ships boats','Q':'furniture','R':'temple sacred emblems','S':'crowns clothes staves','T':'war hunting weapons','U':'farming crafts tools','V':'rope baskets bags','W':'jars vessels','X':'bread loaves','Y':'writing games music','Z':'strokes','AA':'unclassified'}
def line(c):
    ch=chr(c); n=name(c).lower()
    if n.startswith('egyptian hieroglyph '):
        code=n.split()[-1].upper(); m=re.match(r'([A-Z]+)0*(\d+)([A-Z]*)$',code)
        if m: n='%s%s%s, %s'%(m[1],m[2],m[3],CAT.get(m[1],'')) ; n='hieroglyph '+n
    if ch in KW: n=KW[ch]+', '+n
    return '%s\t\t%s'%(ch,n)
S=[('Cuneiform',R((0x12000,0x1254F))),
('Hieroglyphs',R((0x13000,0x1342F))),
('Ancient',R((0x101D0,0x101FD),(0x10600,0x1077F),(0x10000,0x100FA),(0x14400,0x14646),(0x10800,0x1083F),(0x10900,0x1091F),(0x10840,0x1085F),(0x10860,0x1087F),(0x10880,0x108AF),(0x10A60,0x10A9F),(0x16A0,0x16F8),(0x10330,0x1034A),(0x10300,0x1032F),(0x1680,0x169C),(0x10380,0x103D5),(0x10C00,0x10CFF),(0x10280,0x102D0),(0x10920,0x1093F),(0x10980,0x109FF),(0x10B00,0x10B7F),(0x10A00,0x10A58),(0x11000,0x1104D),(0x2C00,0x2C5F),(0x2C80,0x2CFF),(0x800,0x83E),(0x840,0x85E),(0x10350,0x1037A),(0x10500,0x10563),(0x10F00,0x10F59))),
('Arabic',R((0xFDF0,0xFDFF),(0xFD3E,0xFD4F),(0x6DD,0x6DE),(0x6E9,0x6E9),(0x600,0x60F),(0x66A,0x66D),(0x6FD,0x6FE),(0xFC00,0xFD3D),(0xFD50,0xFDC7))),
('Stars',[c for c in R((0x2600,0x26FF),(0x2700,0x27BF),(0x2B50,0x2B5F),(0x2BC0,0x2BFF)) if re.search('STAR|ASTERISK|SNOWFLAKE|SPARKLE|SUN|MOON|FLOWER|FLORETTE|ROSETTE|COMET|FLORAL|TEARDROP',name(c))]),
('Symbols',R((0x2600,0x2647),(0x2660,0x2668),(0x2670,0x267F),(0x2690,0x26FF),(0x2701,0x2775),(0x2300,0x23FF),(0x2100,0x214F))),
('Astrology',R((0x2648,0x2653),(0x263D,0x2647),(0x26B3,0x26BC),(0x2BD0,0x2BDF),(0x2BE0,0x2BE7),(0x2BF0,0x2BFF),(0x26CE,0x26CE),(0x26E2,0x26E2),(0x260A,0x260D))),
('Alchemy',R((0x1F700,0x1F77F))),
('Games',R((0x2654,0x265F),(0x1FA00,0x1FA6D),(0x2680,0x268F),(0x1F0A0,0x1F0F5),(0x1F000,0x1F02B),(0x1F030,0x1F093))),
('I Ching',R((0x2630,0x2637),(0x4DC0,0x4DFF),(0x1D300,0x1D356))),
('Music',R((0x2669,0x266F),(0x1D100,0x1D1EA),(0x1D200,0x1D245))),
('Arrows',R((0x2190,0x21FF),(0x27F0,0x27FF),(0x2794,0x27BE),(0x2900,0x297F),(0x2B00,0x2B4F),(0x2B5A,0x2BAF),(0x1F800,0x1F8AD))),
('Shapes',R((0x25A0,0x25FF),(0x2500,0x259F),(0x2B12,0x2B2F),(0x1F780,0x1F7D8),(0x1F650,0x1F67F))),
('Math',R((0x2200,0x22FF),(0x2A00,0x2AFF),(0x27C0,0x27EF),(0x2980,0x29FF),(0x2150,0x218B),(0x2070,0x209C))),
('Money',R((0x24,0x24),(0xA2,0xA5),(0x20A0,0x20C0))),
('Circled',R((0x2460,0x24FF),(0x2776,0x2793),(0x1F100,0x1F16F),(0x3200,0x32FF))),
('Braille',R((0x2800,0x28FF))),
('Radicals',R((0x2F00,0x2FD5),(0x2E80,0x2EF3),(0x31C0,0x31E3)))]
seen=set(); o=[]
for t,cs in S:
    o.append('#'+t); k=0
    for c in cs:
        if (t,c) in seen or U.category(chr(c))[0] in 'MCZ' : continue
        seen.add((t,c)); o.append(line(c)); k+=1
    print(t,k)
open(OUT+'signs.txt','w',encoding='utf-8').write('\n'.join(o)+'\n')
# Kanji
B='kanji-inspector/dist/db/'
rd={r[0]:r[1:] for r in sqlite3.connect('file:%sReadings.db?mode=ro'%B,uri=True).execute('select codepoint,kMandarin,kJapanese,kDefinition from Readings')}
def jis(c):
    try: b=chr(c).encode('euc_jp')
    except UnicodeEncodeError: return 0
    return b[0]-0xA0 if len(b)==2 else 0
pl={int(l[2:].split(':')[0],16) for l in open('pinyin-data/kHanyuPinlu.txt',encoding='utf-8') if l.startswith('U+')}
t8={int(l[2:].split(':')[0],16) for l in open('pinyin-data/kMandarin_8105.txt',encoding='utf-8') if l.startswith('U+')}
def rank(c):
    j1=16<=jis(c)<=47
    if j1 and c in pl: return 0
    if j1 or c in pl: return 1
    return 2
g={0:[],1:[],2:[]}
for c,(m,j,d) in sorted(rd.items()):
    if not(0x4E00<=c<=0x9FFF or 0x3400<=c<=0x4DBF): continue
    if not(m or j or d) or (c<0x4E00 and not d): continue
    if not d and not jis(c) and c not in t8: continue
    d=re.sub(r'\([^)]*\)','',d or ''); d=re.sub(r'\s+',' ',d).strip(' ;,').lower()
    if len(d)>70: d=d[:70].rsplit(' ',1)[0].rstrip(' ;,')
    j=' '.join((j or '').split()[:6])
    g[rank(c)].append('%s\t%s\t%s'%(chr(c),' '.join(x for x in((m or ''),j) if x),d))
open(OUT+'kanji.txt','w',encoding='utf-8').write('#Kanji\n'+'\n'.join(g[0]+g[1])+'\n#\n'+'\n'.join(g[2])+'\n')
print({k:len(v) for k,v in g.items()}); print([l for k in g for l in g[k] if l[0] in '水山愛龍龙咖'])
