/** Tailwind CSS 3.4.17 build for the admin pages (scripts/build-admin-css.sh). */
const theme = require('./tailwind.theme.js');

module.exports = {
    content: [
        './src/main/resources/templates/admin/**/*.html',
        // The required-field mark and note are shared with the site pages.
        './src/main/resources/templates/fragments/form.html',
        './src/main/resources/templates/fragments/name-box.html',
        './src/main/resources/templates/fragments/error-picture.html',
        // The parts that dress a collection are shared with the member's own page.
        './src/main/resources/templates/collection/dressing.html',
        // The eye button of password fields is shared with the site pages.
        './src/main/resources/static/site-ui/password-reveal.js',
        // The member level mark is shown on the admin member list too.
        './src/main/resources/templates/fragments/level.html',
        './src/main/resources/static/admin/**/*.js',
        // The lock of a secret post (fragments/board.html :: secretMark), the only part of that file shown here.
        {raw: 'text-faint align-[-0.125em]'},
        // Badge colors kept in Java (AuditActionBadges). Its Java keywords add one unused rule (.static).
        './src/main/java/**/*Badges.java',
    ],
    // Colours and corners come from the site theme (tailwind.theme.js), as on the site pages.
    theme: {
        extend: theme,
    },
    plugins: [],
};
