/** The colours and corners both Tailwind builds share (tailwind.config.js for the admin pages, tailwind.site.config.js
 *  for the public and member pages), so every page follows the site theme (site.theme). */
const shades = [50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 950];
// A colour read from a CSS variable that holds a whole colour (src/main/tailwind/site.css), still usable with Tailwind's
// opacity forms such as bg-indigo-600/10.
const fromVariable = name => `color-mix(in oklab, var(${name}) calc(<alpha-value> * 100%), transparent)`;
const scale = prefix => Object.fromEntries(shades.map(shade => [shade, fromVariable(`--${prefix}-${shade}`)]));

// The pages keep their Tailwind colour classes, but every colour comes from the site's daisyUI theme
// (site.theme, src/main/tailwind/daisyui-themes.css and theme-variables.css): slate-* is the theme's text on its page
// colours, faint the one tone of icons that stay in the background, indigo-* its main colour (--brand-*, which a
// site's own theme may set), and the status colours its success,
// error, warning and info. So one theme change recolours every page, dark themes included, without touching the
// templates. Corners follow the theme too: cards (rounded-2xl, rounded-xl) take its box corners, buttons and fields
// (rounded-lg, rounded-md) its button corners.
module.exports = {
    colors: {
        faint: fromVariable('--jb-faint'),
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
    borderRadius: {
        md: 'calc(var(--rounded-btn, 0.5rem) * 0.75)',
        lg: 'var(--rounded-btn, 0.5rem)',
        xl: 'calc(var(--rounded-box, 1rem) * 0.75)',
        '2xl': 'var(--rounded-box, 1rem)',
    },
};
