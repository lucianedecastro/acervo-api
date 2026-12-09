# 001 — Pente fino do MVP: especificação

- **Status:** entregue em 04/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O MVP seria apresentado e uma revisão geral encontrou falhas que expunham dados ou quebravam telas: o perfil público mostrava rascunhos e campos internos dos itens, a atleta não conseguia editar o próprio perfil, excluir uma atleta com itens deixava itens órfãos, editar uma atleta no admin trocava a senha dela e zerava dados financeiros, e o filtro de login executava as requisições duas vezes.

## Histórias de usuária

- Como **visitante**, quero ver no perfil de uma atleta só os itens publicados, para confiar no que o Acervo mostra.
- Como **atleta**, quero editar minha biografia e meus dados de contato sem depender da curadoria.
- Como **curadora**, quero editar uma atleta sem apagar sem querer o contrato, os dados de recebimento ou a senha dela.

## Requisitos funcionais

- **RF-01.** O perfil público devolve só itens com status público (`PUBLICADO`, `DISPONIVEL_LICENCIAMENTO`, `MEMORIAL`), num formato de resposta próprio, sem preço, hash, curador ou restrições.
- **RF-02.** A curadoria lista itens de qualquer status, também filtrando por atleta.
- **RF-03.** A atleta logada edita só os próprios campos permitidos (biografia, nome social, modalidades, contato, representação, recebimento).
- **RF-04.** Excluir uma atleta que tem itens devolve erro de conflito com mensagem clara.
- **RF-05.** Atleta com verificação rejeitada sai do público.
- **RF-06.** O cadastro pelo admin gera endereço (slug) único, e editar o nome não muda o endereço.
- **RF-07.** No formulário do admin, campo vazio mantém o valor atual (senha, dados financeiros, contrato).
- **RF-08.** Os tipos de item do site são iguais aos da API.
- **RF-09.** Textos ricos (biografia, história) passam por sanitização antes de virar HTML.

## Regras de negócio

- **RN-01.** Item que não está publicado nunca aparece no perfil público.
- **RN-02.** A atleta não altera dados que só a curadoria controla (verificação, status, contrato).

## Critérios de aceite

- **CA-01.** Dado um item em `RASCUNHO`, quando alguém abre o perfil público da titular, então o item não aparece.
- **CA-02.** Dada uma atleta com itens, quando a curadoria tenta excluí-la, então recebe 409 e a mensagem diz por quê.
- **CA-03.** Dada uma requisição autenticada, quando passa pelo filtro de JWT, então a cadeia de filtros roda **uma** vez.
- **CA-04.** Dado o formulário do admin sem senha digitada, quando a curadoria salva, então a senha da atleta não muda.

## Fora do escopo

- Novas funcionalidades. Esta spec só corrige o que já existia.

## Princípios da constituição envolvidos

- Artigo 5 (dados internos fora das respostas públicas) e Artigo 8 (teste para cada regra corrigida).
