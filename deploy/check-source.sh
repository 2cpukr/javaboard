#!/bin/sh
# Looks at the code of each folder before it is built (update-build.sh, INSTALL.md 10.1): that it is what the main branch
# on GitHub has, that GitHub's tests passed on it, and which pull requests came in since the last build. Exits with 1
# when somebody should look first: code that is not on main, code that came in without a pull request, failed tests, or
# GitHub not answering. Exits with 2 when git pull is all it takes: the tests failed on this code, but newer code is there.
# Exits with 3 only with --tested: nothing is wrong, but the tests on GitHub have not ended.
#
#   deploy/check-source.sh <folder>...           check
#   deploy/check-source.sh --tested <folder>...  the same for a build that nobody watches (auto-build.sh)
#   deploy/check-source.sh --built <folder>...   note that what was checked is built; the next check starts there
#
# Only git, curl and what anyone may read on GitHub, without signing in: at most a few of the 60 requests an hour
# that GitHub gives an address. It cannot see code in a pull request that was merged with bad intent, nor protect from
# a changed copy of itself: git pull brings this script too.
set -u

checked=refs/javaboard/checked
built=refs/javaboard/built
recent=20

git_() { git -C "$dir" -c core.fileMode=false -c core.quotePath=false "$@"; }

# Names and titles are written by others: nothing in them may steer the terminal.
plain() { LC_ALL=C tr -d '\000-\010\013-\037\177'; }

# What GitHub answers goes to $answer; prints the status code, 000 without a connection.
api() { curl -sSL -m 60 -o "$answer" -w '%{http_code}' "https://api.github.com/repos/$repo/$1" 2> /dev/null || :; }

unknown() {
    echo "$name: GitHub에서 $1 확인하지 못했습니다(응답 ${2:-없음}). 인터넷 연결을 보거나, 한 시간에 60번인 조회 한도를 넘었으면 나중에 다시 합니다."
    exit 1
}

# What GitHub's tests said about commit $1 of main, in $result. Only the run of the push itself: the daily one may cover
# less (tests.yml).
find_result() {
    code=$(api "actions/workflows/tests.yml/runs?event=push&branch=$branch&head_sha=$1&per_page=1")
    case $code in
        200) result=$(grep -oE '"conclusion": *("[a-z_]+"|null)' "$answer" | head -n 1 | sed -E 's/.*: *//; s/"//g') ;;
        404) result= ;;
        *) unknown "테스트 결과를" "$code" ;;
    esac
    case $result in
        success) tests="GitHub 테스트를 통과했습니다" ;;
        null) tests="GitHub 테스트가 아직 끝나지 않았습니다" ;;
        '') tests="GitHub 테스트 기록은 없습니다" ;;
        cancelled | skipped) tests="GitHub 테스트는 끝까지 돌지 않았습니다" ;;
        *) result=failed; tests="GitHub 테스트가 실패했습니다" ;;
    esac
}

# One line for a commit on main: "#12 title" for a pull request merged with the usual message, else its first line.
title() {
    number=$(git_ log -1 --format=%s "$1" | sed -nE 's/^Merge pull request (#[0-9]+) from .*/\1/p')
    if [ -n "$number" ]; then
        echo "$number $(git_ log -1 --format=%b "$1" | sed -n 1p)"
    else
        git_ log -1 --format=%s "$1"
    fi | plain
}

# The commits in $new that no merged pull request brought, in $direct. $uses_pr stays empty in a repository
# that has never merged one, $cut says that the search stopped before the end.
find_direct() {
    direct=$new
    uses_pr=
    cut=
    page=1
    while [ -n "$direct" ] && [ "$page" -le 5 ]; do
        code=$(api "pulls?state=closed&base=$branch&sort=updated&direction=desc&per_page=100&page=$page")
        [ "$code" = 200 ] || return 1
        if grep -q '"merged_at": *"' "$answer"; then uses_pr=yes; fi
        merges=$(grep -oE '"merge_commit_sha": *"[0-9a-f]{40}"' "$answer" | grep -oE '[0-9a-f]{40}')
        [ -n "$merges" ] || break
        direct=$(echo "$direct" | grep -vxF -e "$merges")
        [ "$(echo "$merges" | wc -l)" -ge 100 ] || break
        page=$((page + 1))
    done
    [ -n "$uses_pr" ] || return 0
    # The list names only the last commit of a pull request that was merged by rebase: ask for each of the others.
    left=$direct
    direct=
    for commit in $left; do
        code=$(api "commits/$commit/pulls")
        [ "$code" = 200 ] || return 1
        if ! grep -q '"merged_at": *"' "$answer"; then
            direct="$direct $commit"
            # Enough to stop the build, and requests are few.
            if [ "$(echo "$direct" | wc -w)" -ge 10 ]; then cut=yes; break; fi
        fi
    done
}

check() {
    name=$(basename "$dir")
    problem=0
    if [ ! -e "$dir/.git" ]; then
        echo "$name: git으로 받은 폴더가 아니라 확인하지 않습니다."
        return 0
    fi
    if ! head=$(git_ rev-parse --verify HEAD); then
        echo "$name: git으로 이 폴더를 읽지 못해 확인하지 못했습니다."
        return 1
    fi
    git_ update-ref -d "$checked"
    repo=$(git_ config --get remote.origin.url \
        | sed -nE 's#^(https?://([^/@]*@)?|ssh://git@|git@)github\.com[:/]+([^/]+/[^/]+)/*$#\3#p' | sed 's/\.git$//')
    if [ -z "$repo" ]; then
        echo "$name: GitHub에서 받은 폴더가 아니라 확인하지 않습니다."
        return 0
    fi

    # create-admin.sh is deleted after the installation (INSTALL.md 6); a file that is gone adds nothing to the build.
    changed=$(git_ status --porcelain --untracked-files=no | grep -vxF ' D create-admin.sh'
        git_ ls-files --others --exclude-standard -- src custom gradle buildSrc gradle.properties '*.gradle' '*.gradle.kts' \
            | sed 's/^/?? /')
    if [ -n "$changed" ]; then
        echo "$name: GitHub에 없는, 이 폴더에서만 바뀐 파일이 있습니다."
        echo "$changed" | head -n "$recent" | plain | sed 's/^/  /'
        problem=1
    fi

    branch=$(git_ ls-remote --symref origin HEAD 2> /dev/null | sed -nE 's#^ref: refs/heads/([^[:space:]]+)[[:space:]]HEAD$#\1#p')
    if [ -z "$branch" ] || ! git_ fetch -q --no-tags origin "refs/heads/$branch" 2> /dev/null \
            || ! main=$(git_ rev-parse --verify -q FETCH_HEAD); then
        unknown "최신 코드를"
    fi
    same=
    behind=
    if git_ merge-base --is-ancestor "$head" "$main"; then
        on_main=$head
        # Not the same with the files listed above.
        if [ -n "$changed" ]; then :
        elif [ "$head" = "$main" ]; then
            same=yes
        else
            behind=yes
            echo "$name: 최신 코드가 아닙니다. 아직 받지 않은 새 코드가 $(git_ rev-list --first-parent --count "$main" "^$head")개 있습니다."
            echo "  받으려면: git -C $dir pull"
        fi
    else
        on_main=$(git_ merge-base "$head" "$main") || on_main=
        echo "$name: GitHub의 $branch에 없는 커밋이 있습니다."
        git_ log -n "$recent" --format='  %h %cs %an: %s' "$head" "^$main" | plain
        problem=1
    fi
    [ -n "$on_main" ] || return 1

    since=$(git_ rev-parse --verify -q "$built")
    if [ -z "$since" ]; then
        new=$(git_ rev-list --first-parent -n "$recent" "$on_main")
    else
        new=$(git_ rev-list --first-parent "$on_main" "^$since")
        if ! git_ merge-base --is-ancestor "$since" "$main"; then
            echo "$name: 지난번에 빌드한 코드가 GitHub의 $branch에서 사라졌습니다. 누가 기록을 바꿨는지 확인하세요."
            problem=1
        fi
    fi

    if ! find_direct; then
        [ "$code" = 404 ] || unknown "PR을" "$code"
        # A repository that only its owner can see: the comparison with git is all there is.
        [ -z "$same" ] || echo "$name: GitHub의 $branch과 같은 코드입니다. 비공개 저장소라 PR과 테스트 결과는 볼 수 없습니다."
        [ -z "$behind" ] || echo "  비공개 저장소라 PR과 테스트 결과는 볼 수 없습니다."
        git_ update-ref "$checked" "$on_main"
        return "$problem"
    fi
    if [ -n "$uses_pr" ] && [ -n "$direct" ]; then
        echo "$name: PR 없이 $branch에 들어온 코드가 있습니다. 누가 왜 넣었는지 확인하세요."
        for commit in $direct; do
            git_ log -1 --format='  %h %cs %an: %s' "$commit" | plain
            echo "    https://github.com/$repo/commit/$commit"
        done
        [ -z "$cut" ] || echo "  더 있을 수 있습니다: https://github.com/$repo/commits/$branch"
        problem=1
    fi

    find_result "$on_main"
    [ -z "$same" ] || echo "$name: GitHub의 $branch과 같은 코드이고, $tests."
    [ -z "$behind" ] || echo "  지금 이 폴더의 코드: $tests."
    if [ "$result" = failed ]; then
        [ -n "$same$behind" ] || echo "$name: $tests."
        echo "  https://github.com/$repo/commit/$on_main"
        if [ -z "$behind" ]; then
            problem=1
        else
            find_result "$main"
            echo "  받지 않은 최신 코드: $tests."
            if [ "$result" = failed ]; then problem=1
            elif [ "$problem" = 0 ]; then
                # The pull requests are listed by the build after the pull.
                return 2
            fi
        fi
    fi

    # Like above, the pull requests are listed by the build that comes later.
    if [ "$result" = null ] && [ -n "$tested" ] && [ "$problem" = 0 ]; then return 3; fi

    if [ -n "$since" ] && [ -n "$new" ] && [ -z "$cut" ]; then
        if [ -n "$uses_pr" ] && [ -n "$direct" ]; then
            new=$(echo "$new" | grep -vxF -e "$(printf '%s\n' $direct)")
        fi
        count=$(echo "$new" | grep -c .)
        if [ "$count" = 0 ]; then :
        elif [ -n "$uses_pr" ]; then echo "  지난 빌드 뒤 들어온 PR:"; else echo "  지난 빌드 뒤 들어온 코드(PR을 쓰지 않는 저장소):"; fi
        for commit in $(echo "$new" | head -n "$recent"); do
            echo "  - $(title "$commit")"
        done
        [ "$count" -le "$recent" ] || echo "  - 그 밖에 $((count - recent))개: https://github.com/$repo/commits/$branch"
    fi
    git_ update-ref "$checked" "$on_main"
    return "$problem"
}

if [ "${1:-}" = --built ]; then
    shift
    for dir; do
        if [ -e "$dir/.git" ] && commit=$(git_ rev-parse --verify -q "$checked"); then
            git_ update-ref "$built" "$commit" && git_ update-ref -d "$checked"
        fi
    done
    exit 0
fi

tested=
if [ "${1:-}" = --tested ]; then
    shift
    tested=yes
fi
answer=$(mktemp) || exit 1
trap 'rm -f "$answer"' EXIT
trap 'exit 1' HUP INT TERM
failed=0
for dir; do
    # In a subshell of its own, without the trap that removes the file.
    (trap - EXIT; check)
    case $? in
        0) ;;
        2) [ "$failed" = 1 ] || failed=2 ;;
        3) [ "$failed" != 0 ] || failed=3 ;;
        *) failed=1 ;;
    esac
done
exit "$failed"
