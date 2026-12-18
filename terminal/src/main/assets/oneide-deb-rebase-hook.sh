#!/@@PREFIX@@/bin/bash
set -euo pipefail

readonly prefix_dir="@@PREFIX@@"
readonly app_data_dir="@@APP_DATA_DIR@@"
readonly source_data_dir="@@SOURCE_DATA_DIR@@"
readonly source_data_pattern="/data/data/com[.]termux"
readonly dpkg_deb="$prefix_dir/bin/dpkg-deb"

export PATH="$prefix_dir/bin:/system/bin:/system/xbin"
export LD_LIBRARY_PATH="$prefix_dir/lib"
export TMPDIR="$prefix_dir/tmp"

work_dir=""

cleanup() {
    if [[ -n "$work_dir" ]]; then
        rm -rf -- "$work_dir"
        work_dir=""
    fi
}
trap cleanup EXIT

rebase_text_files() {
    local directory="$1"
    local matches_file
    local file
    local status=0

    [[ -d "$directory" ]] || return 0
    matches_file="$work_dir/matches.nul"
    grep -rlIFZ -- "$source_data_dir" "$directory" > "$matches_file" || status=$?
    if [[ "$status" -gt 1 ]]; then
        rm -f -- "$matches_file"
        return "$status"
    fi
    while IFS= read -r -d '' file; do
        [[ -f "$file" && ! -L "$file" ]] || continue
        sed -i "s|$source_data_pattern|$app_data_dir|g" "$file"
    done < "$matches_file"
    rm -f -- "$matches_file"
}

rebase_symlinks() {
    local directory="$1"
    local link
    local target

    [[ -d "$directory" ]] || return 0
    while IFS= read -r -d '' link; do
        target="$(readlink -- "$link")"
        case "$target" in
            "$source_data_dir"|"$source_data_dir"/*)
                target="$app_data_dir${target#"$source_data_dir"}"
                rm -- "$link"
                ln -s -- "$target" "$link"
                ;;
        esac
    done < <(find "$directory" -type l -print0)
}

normalize_maintainer_scripts() {
    local debian_dir="$1"
    local script

    for script in preinst postinst prerm postrm config; do
        if [[ -f "$debian_dir/$script" ]]; then
            chmod 0755 -- "$debian_dir/$script"
        fi
    done
}

wrap_update_alternatives() {
    local target_tree="$1"
    local binary="$target_tree/bin/update-alternatives"
    local real="$target_tree/bin/update-alternatives.real"
    local magic

    if [[ -f "$binary" ]]; then
        magic="$(od -An -N4 -tx1 -- "$binary" | tr -d '[:space:]')"
        if [[ "$magic" == "7f454c46" ]]; then
            mv -f -- "$binary" "$real"
        elif [[ ! -f "$real" ]]; then
            printf 'Unable to preserve update-alternatives from package: %s\n' "$binary" >&2
            return 1
        fi
    fi
    [[ -f "$real" ]] || return 0

    cat > "$binary" <<EOF
#!$prefix_dir/bin/bash
readonly prefix="$prefix_dir"
exec "\$prefix/bin/update-alternatives.real" \\
    --admindir "\$prefix/var/lib/dpkg/alternatives" \\
    --altdir "\$prefix/etc/alternatives" \\
    --instdir "\$prefix" \\
    --log "\$prefix/var/log/alternatives.log" \\
    "\$@"
EOF
    chmod 0755 -- "$binary" "$real"
}

rebase_package() {
    local package="$1"
    local source_tree
    local target_tree
    local rebased_package
    local replacement

    work_dir="$(mktemp -d "$prefix_dir/tmp/oneide-deb.XXXXXXXX")"
    "$dpkg_deb" --raw-extract "$package" "$work_dir/package"

    source_tree="$work_dir/package$source_data_dir"
    if [[ ! -d "$source_tree" ]]; then
        cleanup
        return 0
    fi

    target_tree="$work_dir/package$app_data_dir"
    mkdir -p -- "$(dirname "$target_tree")"
    if [[ -e "$target_tree" || -L "$target_tree" ]]; then
        printf 'Package contains conflicting app-prefix paths: %s\n' "$package" >&2
        return 1
    fi
    mv -- "$source_tree" "$target_tree"
    rmdir -p -- "$work_dir/package/data/data" 2>/dev/null || true

    rebase_text_files "$work_dir/package/DEBIAN"
    normalize_maintainer_scripts "$work_dir/package/DEBIAN"
    rebase_text_files "$target_tree"
    rebase_symlinks "$target_tree"
    wrap_update_alternatives "$target_tree/files/usr"

    rebased_package="$work_dir/package.rebased.deb"
    "$dpkg_deb" -Zzstd -z1 --build "$work_dir/package" "$rebased_package"
    replacement="$package.oneide-rebased.$$"
    cp -- "$rebased_package" "$replacement"
    mv -f -- "$replacement" "$package"
    cleanup
}

set -f
while IFS= read -r line || [[ -n "$line" ]]; do
    [[ -n "$line" ]] || continue
    read -r -a fields <<< "$line"
    for candidate in "${fields[@]}"; do
        case "$candidate" in
            *.deb)
                if [[ -f "$candidate" ]]; then
                    rebase_package "$candidate"
                fi
                ;;
        esac
    done
done