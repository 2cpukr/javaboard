"use strict";

// The holiday picture at the top (fragments/decoration.html) goes into the header, whichever header the site has, so it lies
// between the header's background and its logo and links (site-decoration.css). It is out of sight until then.
document.getElementById("site-header")?.prepend(document.querySelector(".top-picture"));
