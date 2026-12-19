/**
 * Generates src/main/tailwind/daisyui-themes.css: the colours of the site themes (daisyUI 4 themes as CSS variables)
 * and daisyUI's base rule, nothing else. Run by scripts/build-site-themes.sh only when a theme is added or changed;
 * the normal CSS build (scripts/build-admin-css.sh, standalone Tailwind CLI) just imports the result.
 */
const lightTheme = require('daisyui/src/theming/themes')['light'];

module.exports = {
    content: [{ raw: '' }],
    corePlugins: [],
    plugins: [require('daisyui')],
    daisyui: {
        // The themes of 관리자 > 사이트 설정 > 사이트 테마 (service/settings/SiteTheme.BUILT_IN, same ids). The first
        // is the default: daisyUI's light theme in javaboard's own colours (indigo on white and slate), so a site that
        // picks nothing looks as before.
        themes: [
            {
                javaboard: {
                    ...lightTheme,
                    primary: '#4f46e5',
                    'primary-content': '#ffffff',
                    'base-100': '#ffffff',
                    'base-200': '#f1f5f9',
                    'base-300': '#e2e8f0',
                    'base-content': '#0f172a',
                },
            },
            'dark',
            'dim',
            'corporate',
            'nord',
            'winter',
            'emerald',
            'cupcake',
            // Flowbite's palette (https://github.com/themesberg/flowbite, MIT): blue-700 on white and grey, 8px corners.
            {
                flowbite: {
                    ...lightTheme,
                    primary: '#1d4ed8',
                    'primary-content': '#ffffff',
                    'base-100': '#ffffff',
                    'base-200': '#f9fafb',
                    'base-300': '#e5e7eb',
                    'base-content': '#111827',
                    info: '#1c64f2',
                    success: '#0e9f6e',
                    warning: '#c27803',
                    error: '#e02424',
                    '--rounded-box': '0.5rem',
                    '--rounded-btn': '0.5rem',
                },
            },
            // TailAdmin's palette (https://github.com/TailAdmin/tailadmin-free-tailwind-dashboard-template, MIT):
            // brand-500 on white and grey, 16px cards, 8px buttons.
            {
                tailadmin: {
                    ...lightTheme,
                    primary: '#465fff',
                    'primary-content': '#ffffff',
                    'base-100': '#ffffff',
                    'base-200': '#f9fafb',
                    'base-300': '#e4e7ec',
                    'base-content': '#1d2939',
                    info: '#0ba5ec',
                    success: '#12b76a',
                    warning: '#f79009',
                    error: '#f04438',
                    '--rounded-box': '1rem',
                    '--rounded-btn': '0.5rem',
                },
            },
            // HyperUI's palette (https://github.com/markmead/hyperui, MIT): Tailwind's indigo-600 on white and neutral
            // grey, small corners.
            {
                hyperui: {
                    ...lightTheme,
                    primary: '#4f46e5',
                    'primary-content': '#ffffff',
                    'base-100': '#ffffff',
                    'base-200': '#f9fafb',
                    'base-300': '#e5e7eb',
                    'base-content': '#111827',
                    info: '#0284c7',
                    success: '#059669',
                    warning: '#d97706',
                    error: '#dc2626',
                    '--rounded-box': '0.375rem',
                    '--rounded-btn': '0.25rem',
                },
            },
            // Meraki UI's palette (https://github.com/merakiuilabs/merakiui, MIT): blue-500 on white and grey, soft
            // rounded cards with a shadow.
            {
                merakiui: {
                    ...lightTheme,
                    primary: '#3b82f6',
                    'primary-content': '#ffffff',
                    'base-100': '#ffffff',
                    'base-200': '#f3f4f6',
                    'base-300': '#e5e7eb',
                    'base-content': '#1f2937',
                    info: '#3b82f6',
                    success: '#10b981',
                    warning: '#f59e0b',
                    error: '#ef4444',
                    '--rounded-box': '0.5rem',
                    '--rounded-btn': '0.5rem',
                },
            },
        ],
        darkTheme: false,
        styled: false,
        utils: false,
        logs: false,
    },
};
