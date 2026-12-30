# shellcheck shell=sh
# One at a time in the site's folder: a build, the automatic pull before it, and the switch to what was built. Read by
# auto-build.sh, update-build.sh and update-switch.sh, not run by itself.

# Fails when another of them is at work. Held on descriptor 9 until the script ends, so whatever goes on running after it
# (the site) is started with 9>&-. Without flock (macOS) there is no lock, and no cron job of ours either.
lock_build() {
    command -v flock > /dev/null || return 0
    mkdir -p build
    exec 9> build/update.lock
    flock -n 9
}
