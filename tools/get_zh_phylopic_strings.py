#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Extract PhyloPic i18n keys from zh strings.xml for English translation."""
import re
import sys
from pathlib import Path

zh = Path('app/src/main/res/values/strings.xml').read_text(encoding='utf-8')

# The 14 keys missing in en
keys = [
    'phylopic_attribution_title',
    'phylopic_attribution_author',
    'phylopic_attribution_anonymous',
    'phylopic_attribution_links',
    'phylopic_attribution_license_link',
    'phylopic_attribution_contributor_link',
    'phylopic_attribution_page_link',
    'phylopic_attribution_no_links',
    'phylopic_license_cc0',
    'phylopic_license_cc_by_3',
    'phylopic_license_cc_by_sa_3',
    'phylopic_license_cc_by_4',
    'phylopic_license_cc_by_sa_4',
    'phylopic_license_public_domain',
]

for k in keys:
    m = re.search(r'<string name="' + re.escape(k) + r'">([^<]+)</string>', zh)
    if m:
        print(k + ' = ' + m.group(1))
    else:
        print(k + ' = (NOT FOUND)', file=sys.stderr)
