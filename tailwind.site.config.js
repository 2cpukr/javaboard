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
    theme: {
        extend: theme,
    },
    plugins: [],
};
