"""Read-only DEX evidence for native place labels; does not establish runtime support.

Uses the existing InspectMaps.java utility and a local jadx jar. No device access.
"""
import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import subprocess


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java', required=True)
    parser.add_argument('--jadx', required=True)
    parser.add_argument('--apk', required=True)
    parser.add_argument('--output', default='work/analysis/native-places')
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    output = root / args.output
    output.mkdir(parents=True, exist_ok=True)
    apk = Path(args.apk).resolve()

    def inspect(mode, pattern):
        result = subprocess.run([args.java, '-Xmx3g', '-cp', args.jadx,
                                 str(root / 'tools/InspectMaps.java'), str(apk), mode, pattern],
                                check=True, capture_output=True, text=True, encoding='utf-8')
        (output / f'contract-{mode}.txt').write_text(result.stdout, encoding='utf-8')
        return result.stdout

    types = inspect('types', r'^L(com/google/android/gms/maps/GoogleMap|bjwk|bjyi|cags|bliz|'
                    r'bljb|bpap|buia|blhv|blie|blhu|blht|blhz|bjxk|blgh|blmt|blke|'
                    r'chvz|chsi|chwa|chvu|chvt|chtx);')
    refs = inspect('refs', r'L(bjwk;->ai\(|blja;->a\(|bpap;-><init>\(Lchvz|'
                   r'buia;->k\(|bl(hv|ie|hu|ht);-><init>|bkhy;-><init>|bjbi;-><init>|'
                   r'blhz;->(b|c|d|l)\(|bljo;->(c|d)\(|blke;->(b|c)\(|'
                   r'bljp;-><init>|bkfx;->c\()')
    checks = []

    def require(condition, label):
        checks.append({'check': label, 'passed': condition})

    methods = [
        'Lbjwk;->ai()Lcags;', 'Lbjwk;->ag()Lbuia;',
        'Lcags;->w(Lbjyi;)Lbliz;', 'Lcags;->x(Lbjwn;Lbjyi;)Lbliz;',
        'Lbjyi;-><init>(Lchzb;I)V',
        'Lbliz;->b(Lbjwn;)Lcnbo;', 'Lbliz;->c(Lbjwn;)Lcnbo;',
        'Lbliz;->d()Ljava/lang/Object;', 'Lbliz;->e(Ljava/util/List;Lbjwn;)Lcnbo;',
        'Lbpap;-><init>(Lchvz;Lbjyi;Lblke;Lbuia;)V',
        'Lbpap;->h()V', 'Lbpap;->i()V', 'Lbpap;->j()V', 'Lbpap;->k(Lbjyt;)V',
        'Lbuia;->f(Lchtx;)Lbjxk;', 'Lbuia;->k(Lchtx;Lblke;Lbjxm;)Lblhz;',
        'Lbjxk;->b()V', 'Lbjxk;->c()V', 'Lbjxk;->d()V',
        'Lblhz;->l(Lgcx;Lgcx;)V',
        'Lblgh;-><init>(Lbwrq;Lchsr;)V',
        'Lblmt;->e(Lbjwn;)Lbljo;', 'Lblmt;->f()Lblke;',
    ]
    for method in methods:
        require(f' METHOD {method}\n' in types, method)
    for field in ['Lchvz;->h:Lchsi;', 'Lchvz;->e:Lchvu;', 'Lchwa;->c:Lcncl;',
                  'Lchtx;->h:Lchwa;', 'Lbliz;->b:Lcnbo;']:
        require(f' FIELD {field}\n' in types, field)

    edges = [
        ('Lbliz;->d()Ljava/lang/Object;', 'Lblja;->a(Lchvz;Lblke;)Ljava/lang/Object;'),
        ('Lbljb;->a(Lchvz;Lblke;)Ljava/lang/Object;', 'Lbpap;-><init>(Lchvz;Lbjyi;Lblke;Lbuia;)V'),
        ('Lbpap;-><init>(Lchvz;Lbjyi;Lblke;Lbuia;)V', 'Lbuia;->k(Lchtx;Lblke;Lbjxm;)Lblhz;'),
        ('Lbuia;->k(Lchtx;Lblke;Lbjxm;)Lblhz;', 'Lblhv;-><init>(Lchtx;Lbjod;Lbwgj;Lblke;Lbuia;Lbjxn;Lbjxm;)V'),
        ('Lbuia;->k(Lchtx;Lblke;Lbjxm;)Lblhz;', 'Lblie;-><init>(Lchtx;Lblpp;Lblke;Lbuia;Lbjxm;)V'),
        ('Lbuia;->k(Lchtx;Lblke;Lbjxm;)Lblhz;', 'Lbkfx;->c()Z'),
        ('Lblhv;-><init>(Lchtx;Lbjod;Lbwgj;Lblke;Lbuia;Lbjxn;Lbjxm;)V', 'Lblhu;-><init>(Lblhv;Lchtx;Lblke;)V'),
        ('Lblhv;-><init>(Lchtx;Lbjod;Lbwgj;Lblke;Lbuia;Lbjxn;Lbjxm;)V', 'Lblht;-><init>(Lblhv;Lchtx;Lblke;)V'),
        ('Lblhu;-><init>(Lblhv;Lchtx;Lblke;)V', 'Lbkhy;-><init>(Lbjxn;Lbkwg;Lbkjg;Lbkhj;Lbslw;Lchvz;ILbkji;)V'),
        ('Lblht;-><init>(Lblhv;Lchtx;Lblke;)V', 'Lbjbi;-><init>(Lbkpz;Lcarw;)V'),
        ('Lbpap;->h()V', 'Lblhz;->b()V'),
        ('Lbpap;->i()V', 'Lblhz;->c()V'),
        ('Lbpap;->j()V', 'Lblhz;->d()V'),
        ('Lbpap;->k(Lbjyt;)V', 'Lblhz;->l(Lgcx;Lgcx;)V'),
        ('Lbliz;->b(Lbjwn;)Lcnbo;', 'Lbljo;->c()Lcnbo;'),
        ('Lbliz;->c(Lbjwn;)Lcnbo;', 'Lbljo;->d()Lcnbo;'),
        ('Lblmt;->e(Lbjwn;)Lbljo;', 'Lbljp;-><init>(Lcom/google/common/collect/ImmutableList;FLchsr;)V'),
    ]
    for source, target in edges:
        require(f'{source} REF {target}\n' in refs, f'{source} -> {target}')
    with apk.open('rb') as stream:
        sha = hashlib.file_digest(stream, 'sha256').hexdigest()
    passed = sum(check['passed'] for check in checks)
    result = {'checkedAtUtc': datetime.now(timezone.utc).isoformat(), 'apkSha256': sha,
              'staticOnly': True, 'runtimeVerified': False, 'productionRendererReplaced': False,
              'sampleContainsPublicSdkGoogleMap': 'CLASS Lcom/google/android/gms/maps/GoogleMap;' in types,
              'passed': passed, 'total': len(checks), 'checks': checks}
    (output / 'contract-verification.json').write_text(json.dumps(result, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({key: value for key, value in result.items() if key != 'checks'}, indent=2))
    if passed != len(checks):
        raise SystemExit('Unresolved DEX contracts: ' + str([c['check'] for c in checks if not c['passed']]))


if __name__ == '__main__':
    main()
