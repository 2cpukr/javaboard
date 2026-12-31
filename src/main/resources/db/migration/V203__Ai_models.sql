-- What a model costs is kept with the model (setting ai.models), no longer for each AI company.
DELETE FROM site_settings WHERE setting_key IN ('ai.price.openai.input', 'ai.price.openai.output',
    'ai.price.deepseek.input', 'ai.price.deepseek.output', 'ai.price.claude.input', 'ai.price.claude.output');
