#!/usr/bin/env bash

# Keep these inputs aligned with the path filters in both workflows.
pipeline_is_current() {
    local pipeline=$1
    local root=Sistema/LocaSport/LocaSport
    local common=(.github/scripts/pipeline-paths.sh)
    local paths
    case "$pipeline" in
        backend)
            paths=("$root/src" "$root/.mvn" "$root/pom.xml" "$root/Dockerfile"
                "$root/.dockerignore" "$root/Dockerfile.dockerignore" "$root/mvnw" "$root/mvnw.cmd"
                .github/workflows/deploy.yml .github/scripts/deploy-locasport.sh) ;;
        frontend)
            paths=("$root/frontend" .github/workflows/deploy-frontend.yml
                ":(exclude)$root/frontend/locasport-admin.zip") ;;
        *) return 2 ;;
    esac
    git fetch --no-tags origin refs/heads/main || return 2
    git diff --quiet HEAD FETCH_HEAD -- "${common[@]}" "${paths[@]}" \
        ':(exclude,glob)**/*.md'
}
