/** Tailwind CSS 3.4.17 build for the public and member pages (scripts/build-admin-css.sh). Admin pages have their own. */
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
            // The site's main colour: every indigo-* class reads --brand-<shade> (src/main/tailwind/site.css, indigo
            // unless a site's custom.css sets its own), so a site changes its colour in one place.
            colors: {
                indigo: Object.fromEntries([50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 950]
                    .map(shade => [shade, `rgb(var(--brand-${shade}) / <alpha-value>)`])),
            },
        },
    },
    plugins: [],
};
