import re,json,jieba,os
from pypinyin import lazy_pinyin, Style
# emoji
groups=[];cur=None;skip=re.compile('[\U0001F3FB-\U0001F3FF]')
out=[]
for line in open(os.path.expanduser('~/dl/emoji-test.txt'),encoding='utf8'):
    if line.startswith('# group:'):
        g=line.split(':',1)[1].strip()
        if g=='Component': cur=None;continue
        cur=[g,[]];out.append(cur);continue
    if line.startswith('#') or not line.strip() or cur is None: continue
    cp,rest=line.split(';',1)
    st=rest.split('#')[0].strip()
    if st!='fully-qualified': continue
    s=''.join(chr(int(x,16)) for x in cp.split())
    if skip.search(s): continue
    cur[1].append(s)
with open('app/src/main/assets/emoji.txt','w',encoding='utf8') as f:
    for g,l in out: f.write('## '+g+'\n'+' '.join(l)+'\n')
print([(g,len(l)) for g,l in out])
# pinyin dict from jieba
d={}
p=os.path.join(os.path.dirname(jieba.__file__),'dict.txt')
rows=[]
for line in open(p,encoding='utf8'):
    w,fq,_=line.split()
    fq=int(fq)
    if not re.fullmatch('[\u4e00-\u9fff]+',w) or len(w)>4: continue
    rows.append((w,fq))
rows.sort(key=lambda x:-x[1])
rows=[r for r in rows if r[1]>=60 or len(r[0])==1][:45000]
for w,fq in rows:
    k=''.join(lazy_pinyin(w,style=Style.NORMAL,errors='ignore')).replace('ü','v')
    k=k.replace('u:','v')
    if not k.isascii() or not k.isalpha(): continue
    d.setdefault(k,[]).append((w,fq))
with open('app/src/main/assets/pinyin.txt','w',encoding='utf8') as f:
    for k in sorted(d):
        l=sorted(d[k],key=lambda x:-x[1])[:12]
        f.write(k+' '+' '.join(w for w,_ in l)+'\n')
print(len(d))
