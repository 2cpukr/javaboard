/** Tailwind CSS 3.4.17 build for the public and member pages (scripts/build-admin-css.sh). Admin pages have their own. */
const shades = [50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 950];
// A colour read from a CSS variable that holds a whole colour (src/main/tailwind/site.css), still usable with Tailwind's
// opacity forms such as bg-indigo-600/10.
const fromVariable = name => `color-mix(in oklab, var(${name}) calc(<alpha-value> * 100%), transparent)`;
const scale = prefix => Object.fromEntries(shades.map(shade => [shade, fromVariable(`--${prefix}-${shade}`)]));

module.exports = {
    content: [
        './src/main/resources/templates/**/*.html',
        '!./src/main/resources/templates/admin/**',
        './src/main/resources/static/site-ui/**/*.js',
        // The editor bundle is library code; its own classes are written out in src/main/tailwind/site.css.
        '!./src/main/resources/static/site-ui/editor.js',
    ],
    theme: {
        extend: {
            // The pages keep their Tailwind colour classes, but every colour comes from the site's daisyUI theme
            // (site.theme, src/main/tailwind/daisyui-themes.css): slate-* is the theme's text on its page colours, indigo-* its main colour (--brand-*, which
            // a site's custom.css may still set), and the status colours its success, error, warning and info.
            // So one theme change recolours every page, dark themes included, without touching the templates.
            colors: {
                slate: scale('jb-slate'),
                gray: scale('jb-slate'),
                indigo: scale('brand'),
                emerald: scale('jb-success'),
                green: scale('jb-success'),
                rose: scale('jb-error'),
                red: scale('jb-error'),
                amber: scale('jb-warning'),
                blue: scale('jb-info'),
                sky: scale('jb-info'),
            },
            // Corners follow the theme too: cards (rounded-2xl, rounded-xl) take its box corners, buttons and fields
            // (rounded-lg, rounded-md) its button corners.
            borderRadius: {
                md: 'calc(var(--rounded-btn, 0.5rem) * 0.75)',
                lg: 'var(--rounded-btn, 0.5rem)',
                xl: 'calc(var(--rounded-box, 1rem) * 0.75)',
                '2xl': 'var(--rounded-box, 1rem)',
            },
        },
    },
    plugins: [],
};
