#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Extract zh PhyloPic i18n key-value pairs for translation to en."""
import re
from pathlib import Path

zh = Path('app/src/main/res/values/strings.xml').read_text(encoding='utf-8')

# All 34 PhyloPic keys
keys = [
    'about_phylopic_title',
    'about_phylopic_body',
    'about_phylopic_credit',
    'about_phylopic_visit',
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
    'settings_phylopic_title',
    'settings_phylopic_subtitle',
    'settings_phylopic_enable',
    'settings_phylopic_enable_desc',
    'settings_phylopic_licenses',
    'settings_phylopic_licenses_desc',
    'settings_phylopic_cache_label',
    'settings_phylopic_cache_size_format',
    'settings_phylopic_cache_clear',
    'settings_phylopic_last_sync',
    'settings_phylopic_status_disabled',
    'settings_phylopic_status_enabled',
    'settings_phylopic_status_cleared',
    'settings_phylopic_clear_confirm_title',
    'settings_phylopic_clear_confirm_message',
    'settings_phylopic_clear_confirm_action',
]

for k in keys:
    m = re.search(r'<string name="' + re.escape(k) + r'">([^<]+)</string>', zh)
    if m:
        print(k + '||' + m.group(1))
    else:
        print(k + '||(NOT FOUND)')
