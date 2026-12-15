#!/usr/bin/env bash
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/pipeline-paths.sh"

: "${AZURE_RESOURCE_GROUP:?}" "${AZURE_WEBAPP_NAME:?}" "${DOCKER_IMAGE:?}" "${HEALTH_URL:?}"
: "${GITHUB_SHA:?}" "${IMAGE_DIGEST:?}" "${GITHUB_RUN_ID:?}" "${GITHUB_RUN_ATTEMPT:?}"
candidate_revision="$GITHUB_SHA-$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT"
if [[ ! "$candidate_revision" =~ ^[0-9a-f]{40}-[0-9]+-[0-9]+$ ||
      ! "$IMAGE_DIGEST" =~ ^sha256:[0-9a-f]{64}$ ]]; then
    echo "::error::Revisao ou digest da imagem invalido."
    exit 1
fi

app=(--resource-group "$AZURE_RESOURCE_GROUP" --name "$AZURE_WEBAPP_NAME")
candidate="DOCKER|$DOCKER_IMAGE@$IMAGE_DIGEST"
work=$(mktemp -d)
trap 'rm -f -- "$work/headers" "$work/body"; rmdir -- "$work"' EXIT

azure() { timeout "${AZURE_TIMEOUT:-75}s" az "$@" --only-show-errors; }
image() { azure webapp config show "${app[@]}" --query linuxFxVersion --output tsv; }
set_image() {
    azure webapp config set "${app[@]}" --linux-fx-version "$1" --output none
}

probe() {
    revision=
    code=$(curl --silent --show-error --connect-timeout 4 --max-time "${2:-30}" \
        --header 'Cache-Control: no-cache' --dump-header "$work/headers" \
        --output "$work/body" --write-out '%{http_code}' \
        "$1?deploy_check=$GITHUB_SHA-$RANDOM") || return $?
    revision=$(awk 'tolower($1) == "x-locasport-revision:" { value=$2 }
        END { sub(/\r$/, "", value); print value }' "$work/headers")
}

healthy() { [[ "$code" == 200 ]] && jq -e '.status == "UP"' "$work/body" >/dev/null 2>&1; }
legacy_health() { [[ "$code" == 401 || "$code" == 403 || "$code" == 404 ]]; }
legacy_root() {
    probe "${HEALTH_URL%/actuator/health}/" "$1" && [[ "$code" == 200 ]] &&
        jq -e '.projeto == "LocaSport" and .status == "online"' "$work/body" >/dev/null 2>&1
}

check_previous() {
    local url=$1 kind=$2 result
    if probe "$url" 30; then
        case "$code" in
            408|429|5[0-9][0-9])
                echo "Indisponibilidade HTTP $code ($kind)."
                return 1 ;;
            200) return 0 ;;
        esac
        if [[ "$kind" == actuator ]] && legacy_health; then return 0; fi
        echo "Resposta invalida: HTTP $code inesperado ($kind)."
        return 2
    else
        result=$?
    fi
    case "$result" in
        28) echo "Timeout ao consultar a versao anterior ($kind, curl 28)." ;;
        5|6|7|18|52|55|56) echo "Falha transitoria de transporte ($kind, curl $result)." ;;
        *) echo "Falha de requisicao nao transitoria ($kind, codigo $result)."; return 2 ;;
    esac
    return 1
}

verify_previous() {
    local result
    if check_previous "$HEALTH_URL" actuator; then
        previous_revision=$revision
        if healthy; then return 0; fi
        if legacy_health; then
            check_previous "${HEALTH_URL%/actuator/health}/" legado || return $?
            if jq -e '.projeto == "LocaSport" and .status == "online"' "$work/body" >/dev/null 2>&1; then
                previous_mode=legacy
                return 0
            fi
        fi
        echo "Resposta invalida: o corpo nao confirma a saude da versao anterior."
        return 2
    else
        result=$?
        return "$result"
    fi
}

validate_deployment() {
    local mode=$1 expected_revision=$2 expected_image=$3
    local deadline=$((SECONDS + 900)) remaining limit result matched
    while ((SECONDS < deadline)); do
        remaining=$((deadline - SECONDS))
        limit=$((remaining < 30 ? remaining : 30))
        matched=false
        result=0
        if probe "$HEALTH_URL" "$limit"; then
            if [[ "$mode" == legacy ]]; then
                remaining=$((deadline - SECONDS))
                limit=$((remaining < 30 ? remaining : 30))
                if ((limit > 0)) && legacy_health && legacy_root "$limit"; then matched=true; fi
            elif healthy && [[ "$revision" == "$expected_revision" ]]; then
                matched=true
            fi
        else
            result=$?
        fi
        remaining=$((deadline - SECONDS))
        if [[ "$matched" == true ]] && ((remaining > 0)); then
            limit=$((remaining < 75 ? remaining : 75))
            if [[ "$(AZURE_TIMEOUT=$limit image)" == "$expected_image" ]] && ((SECONDS <= deadline)); then
                return 0
            fi
        fi
        case "$result" in
            28) echo "Timeout no health check ($mode). Aguardando inicializacao." ;;
            0) echo "Aguardando health check e revisao ($mode), HTTP ${code:-indisponivel}." ;;
            *) echo "Health check temporariamente indisponivel ($mode, curl $result)." ;;
        esac
        remaining=$((deadline - SECONDS))
        if ((remaining > 0)); then
            sleep "$((remaining < 10 ? remaining : 10))"
        fi
    done
    echo "::error::Prazo de 15 minutos esgotado na validacao ($mode)."
    return 1
}

previous=$(image)
previous_ref=${previous#DOCKER|}
previous_id=${previous_ref#"$DOCKER_IMAGE"}
if [[ "$previous" != "DOCKER|$DOCKER_IMAGE"* ||
      ! "$previous_id" =~ ^(:[0-9a-f]{40}|@sha256:[0-9a-f]{64})$ ]]; then
    echo "::error::A imagem anterior precisa ter uma referencia SHA ou digest recuperavel."
    exit 1
fi
echo "Referencia anterior: $previous_ref"

previous_mode=actuator
for ((attempt=1; attempt<=5; attempt++)); do
    if verify_previous; then
        break
    else
        result=$?
    fi
    if ((result != 1 || attempt == 5)); then
        echo "::error::Falha ao verificar a versao anterior ($attempt/5). Deploy interrompido."
        exit 1
    fi
    echo "Verificacao da versao anterior $attempt/5 falhou. Nova tentativa em 15 segundos."
    sleep 15
done

if pipeline_is_current backend; then
    :
elif [[ $? == 1 ]]; then
    echo "::notice::Deploy ignorado porque os insumos do backend mudaram em main."
    exit 0
else
    echo "::error::Nao foi possivel verificar os insumos do backend em main."
    exit 1
fi

if azure webapp config appsettings set "${app[@]}" --settings \
    PAGAMENTOS_SIMULACAO_INTERNA_HABILITADA=false SPRING_FLYWAY_ENABLED=false --output none &&
    set_image "$candidate" &&
    [[ "$(image)" == "$candidate" ]] &&
    azure webapp restart "${app[@]}" --output none &&
    validate_deployment actuator "$candidate_revision" "$candidate"; then
    echo "Deploy confirmado para $GITHUB_SHA ($IMAGE_DIGEST)."
    exit 0
fi

echo "::error::Atualizacao ou verificacao falhou. Restaurando $previous_ref."
restart_restored_app() {
    # Parar a aplicação evita validar a versão rejeitada quando o rollback é legado.
    if azure webapp stop "${app[@]}" --output none; then
        azure webapp start "${app[@]}" --output none
    else
        azure webapp restart "${app[@]}" --output none
    fi
}
if set_image "$previous" &&
    [[ "$(image)" == "$previous" ]] &&
    restart_restored_app &&
    validate_deployment "$previous_mode" "$previous_revision" "$previous"; then
    echo "::notice::Imagem anterior restaurada e validada pelo modo $previous_mode."
else
    echo "::error::Rollback nao confirmado. Verifique a imagem configurada e os logs do App Service."
fi
exit 1
