# 016 — Documentação do projeto: especificação

- **Status:** entregue em 09/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Depois de um sprint com 66 pull requests, o README da API tinha 5 linhas, com problema de codificação, e não dizia o que o projeto se tornou. Também não havia registro do processo que levou às entregas, para apresentar o trabalho e passar o bastão a quem for manter.

## Histórias de usuária

- Como **pessoa desenvolvedora** que chega ao repositório, quero entender o que o Acervo é, como a API está organizada e como rodá-la.
- Como **responsável pelo produto**, quero apresentar o sprint num curso de engenharia de software, mostrando as especificações, os planos e as tarefas.

## Requisitos funcionais

- **RF-01.** O README apresenta missão, papéis do Acervo, perfis de uso, arquitetura, módulos e rotas da API, fluxos com status, estrutura do código, como rodar, variáveis de ambiente, testes e deploy.
- **RF-02.** A pasta `specs/` traz a constituição, modelos e uma spec, um plano e uma lista de tarefas por funcionalidade do sprint, ligados aos pull requests.

## Regras de negócio

- **RN-01.** Nenhum valor de variável de ambiente aparece na documentação, só os nomes.
- **RN-02.** A documentação usa o nome atual (Carmen Brandão) e as regras editoriais (sem "pioneira").

## Critérios de aceite

- **CA-01.** Dada uma pessoa nova no projeto, quando ela segue o README, então consegue rodar a API localmente.
- **CA-02.** Dada uma tarefa de qualquer spec, então ela aponta o pull request que a entregou.

## Princípios da constituição envolvidos

- Artigo 5 (nenhum segredo) e Artigo 8 (mudança por pull request).
