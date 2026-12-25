/** Tailwind CSS 3.4.17 build for the public and member pages (scripts/build-admin-css.sh). Admin pages have their own. */
const theme = require('./tailwind.theme.js');

module.exports = {
    content: [
        './src/main/resources/templates/**/*.html',
        '!./src/main/resources/templates/admin/**',
        './src/main/resources/static/site-ui/**/*.js',
        // The editor bundle is library code; its own classes are written out in src/main/tailwind/site.css.
        '!./src/main/resources/static/site-ui/editor.js',
    ],
    // Colours and corners come from the site theme (tailwind.theme.js).
    // Every text is one size, --jb-text-size (src/main/tailwind/site.css); text-mark and text-tiny are for small marks beside a name.
    theme: {
        extend: {
            ...theme,
            fontSize: {
                ...Object.fromEntries(['xs', 'sm', 'base', 'lg', 'xl', '2xl'].map(size =>
                    [size, ['var(--jb-text-size)', { lineHeight: 'calc(var(--jb-text-size) * 10 / 7)' }]])),
                mark: ['var(--jb-mark-size)', { lineHeight: 'calc(var(--jb-mark-size) * 4 / 3)' }],
                tiny: 'var(--jb-tiny-size)',
            },
        },
    },
    plugins: [],
};
