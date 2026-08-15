#!/usr/bin/env python3
import re
c = open('app/src/main/res/values-en/strings.xml', encoding='utf-8').read()
m = re.search(r'<string name="strat_coniss_cut_note">([^<]*)</string>', c)
if m:
    print(repr(m.group(1)))
else:
    print('not found')
