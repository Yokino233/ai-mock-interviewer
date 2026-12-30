"""Verify committed snippet hits offline, using only standard Python."""
from pathlib import Path
import json,re
here=Path(__file__).resolve().parent
cases=[x.split('\t') for x in (here/'../../backend/src/test/resources/rag/cases.tsv').read_text('utf8').splitlines()]
assert len(cases)==36
for version in ['before','after']:
    for method in ['lexical','vector','hybrid']:
        rows=json.loads((here/version/(method+'.json')).read_text('utf8'))
        assert len(rows)==len(cases)
        ranks=[]
        for (role,q,pattern),row in zip(cases,rows):
            assert (role,q,pattern)==(row['role'],row['query'],row['expectedPattern'])
            hits=row['hits']
            assert len(hits)==3 and all(x['docName'].startswith(role+'/') for x in hits)
            rank=next((i for i,x in enumerate(hits,1) if re.search(pattern,x['snippet'],re.I)),0)
            assert rank==row['rank'],q
            ranks.append(rank)
        scores=[sum(0<r<=k for r in ranks) for k in (1,2,3)]
        print(version,method,scores,'/',len(cases))
