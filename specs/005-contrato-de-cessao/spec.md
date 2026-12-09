# 005 — Contrato de cessão da atleta: especificação

- **Status:** entregue em 04/12/2026 (minuta provisória até o texto definitivo da advogada)
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Para licenciar a imagem de uma atleta, o Acervo precisa de um contrato de cessão assinado por ela, pela representante legal ou pelo espólio. Antes, o simples upload de um arquivo marcava o contrato como assinado, sem conferência nenhuma.

## Histórias de usuária

- Como **atleta**, quero baixar a minuta, assinar pelo gov.br e enviar o contrato pelo site.
- Como **curadora**, quero conferir a assinatura do PDF e validar ou recusar o contrato, com motivo.
- Como **atleta histórica sem conta**, quero continuar no memorial sem precisar de contrato.

## Requisitos funcionais

- **RF-01.** O contrato segue o ciclo enviado (`AGUARDANDO_VALIDACAO`) → `VALIDADO` ou `RECUSADO`.
- **RF-02.** A atleta vê a situação, envia o PDF e abre o próprio arquivo por link temporário.
- **RF-03.** A curadoria lista contratos, envia em nome da atleta, valida (informando tipo de assinatura e quem assinou) ou recusa (com motivo).
- **RF-04.** O sistema faz uma conferência automática do PDF: quem assinou, emissor, integridade e alteração depois da assinatura.
- **RF-05.** O hash do contrato validado pode ser selado em blockchain.
- **RF-06.** A lista de contratos mostra quantos itens de cada atleta estão para licenciamento.

## Regras de negócio

- **RN-01.** Só o contrato **validado** pela curadoria conta como assinado.
- **RN-02.** O contrato é exigido só para licenciar. Memorial e pesquisa não dependem dele.
- **RN-03.** Um item só fica disponível para licenciamento se todas as atletas do item tiverem contrato validado (exceto domínio público).
- **RN-04.** Assinaturas aceitas: gov.br, e-CPF ou e-CNPJ. Signatárias: titular, representante legal ou espólio.
- **RN-05.** A conferência automática apoia a do validador oficial do ITI, não a substitui.

## Critérios de aceite

- **CA-01.** Dada uma atleta sem contrato validado, quando a curadoria tenta oferecer um item dela para licenciamento, então recebe erro que diz qual atleta está sem contrato.
- **CA-02.** Dado um PDF alterado depois de assinado, quando a conferência automática roda, então aponta a alteração.
- **CA-03.** Dada uma recusa sem motivo, quando a curadoria envia, então a API recusa.

## Fora do escopo

- O texto jurídico definitivo (a cargo de uma advogada).
- Assinatura dentro do próprio site.

## Princípios da constituição envolvidos

- Artigo 1 (contrato só para licenciar), Artigo 3 (a atleta decide) e Artigo 5 (PDF privado, decisões no log).
