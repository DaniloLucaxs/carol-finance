# Cole este bloco no Cloud Shell da Oracle. Somente consulta, sem criar VM.
(
    set -eu
    region=sa-saopaulo-1
    ad=$(oci iam availability-domain list --region "$region" --query 'data[0].name' --raw-output)
    root=${OCI_TENANCY_ID:-}
    if [[ -z "$root" ]]; then
        root=$(oci iam availability-domain list --region "$region" --query 'data[0]."compartment-id"' --raw-output)
    fi
    if [[ "$ad" != *SA-SAOPAULO-1-AD-1 || "$root" != ocid1.tenancy.* ]]; then
        echo 'Confira a regiao principal e a permissao de leitura do dominio.'
        exit 1
    fi
    capacidade_carol() {
        echo "$1"
        if ! oci compute compute-capacity-report create --region "$region" \
            --availability-domain "$ad" --compartment-id "$root" \
            --shape-availabilities "[$2]" \
            --query 'data."shape-availabilities"[*].{Estado:"availability-status",Quantidade:"available-count"}' \
            --output table; then
            echo 'Consulta indisponivel. Verifique pelo console. Falha de consulta nao significa falta de vagas.'
        fi
    }
    capacidade_carol 'Ampere 2 OCPUs e 8 GB' '{"instanceShape":"VM.Standard.A1.Flex","instanceShapeConfig":{"ocpus":2,"memoryInGBs":8}}'
    capacidade_carol 'Ampere 1 OCPU e 6 GB' '{"instanceShape":"VM.Standard.A1.Flex","instanceShapeConfig":{"ocpus":1,"memoryInGBs":6}}'
    capacidade_carol 'AMD Micro 1 GB, sem Ollama' '{"instanceShape":"VM.Standard.E2.1.Micro"}'
)
