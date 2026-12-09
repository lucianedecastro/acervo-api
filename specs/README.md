# Specs do Acervo Carmen Brandão — Spec-Driven Development

Esta pasta documenta o sprint de **4 a 9 de dezembro de 2026** do Acervo Carmen Brandão da Mulher Brasileira no Esporte no formato de **Spec-Driven Development (SDD)**: cada funcionalidade tem uma especificação (o quê e por quê), um plano técnico (como) e uma lista de tarefas (a execução), todas ligadas aos pull requests que as entregaram.

O sprint foi conduzido por uma dupla: **Luciane de Castro**, responsável pelo produto, e **Claude**, agente de IA da Anthropic, que especificou, planejou, implementou, testou e abriu os pull requests nos dois repositórios do projeto (`acervo-api` e `acervo-front`).

> **Sobre esta documentação.** No sprint, as specs, os planos e as tarefas foram combinados nas conversas entre a responsável e a agente e registrados nas descrições dos pull requests. Esta pasta reconstrói esses artefatos no formato SDD, a partir dos 66 pull requests do sprint e das decisões tomadas, para que fiquem versionados junto do código e sirvam de base para os próximos sprints.

## Como o SDD funcionou no sprint

```
Responsável pelo produto            Agente (Claude)
────────────────────────            ───────────────
1. Intenção ──────────────────────► 2. Especificar  (spec.md)
   "a atleta precisa enviar               histórias, requisitos, regras,
    itens do acervo dela"                 critérios de aceite
                                          │
5. Decidir  ◄──── perguntas ───────  3. Planejar    (plano.md)
   escolhas de produto,                   decisões técnicas, modelo de dados,
   regras editoriais                      rotas, riscos, testes
                                          │
                                     4. Quebrar em tarefas (tarefas.md)
                                          │
                                     6. Implementar e testar
                                          │  mvn verify · tsc · vite build
                                          │  navegador com API simulada
                                          ▼
7. Revisar e fazer o merge ◄──────── Pull request (API primeiro, depois site)
   Render e Vercel publicam
```

Papéis em cada etapa:

| Etapa | Responsável pelo produto | Agente |
| --- | --- | --- |
| Intenção | Descreve o problema e o objetivo | Faz perguntas até entender |
| Especificação | Valida histórias e regras | Escreve requisitos e critérios de aceite |
| Decisões de produto | Decide (por exemplo, o fluxo de licenciamento com análise da curadoria) | Apresenta as opções e recomenda uma |
| Plano | Aprova trocas que mudam custo ou experiência | Decide a arquitetura dentro da constituição |
| Implementação | Testa nas telas | Escreve código e testes automatizados |
| Entrega | Revisa e faz o merge (a `main` é produção) | Abre os PRs na ordem certa de deploy |

A **constituição** ([constituicao.md](constituicao.md)) é o contrato entre as duas: princípios de produto, segurança e engenharia que toda spec respeita. Quando uma spec esbarra nela, a decisão volta para a responsável pelo produto.

## O sprint em números

| Métrica | Valor |
| --- | --- |
| Duração | 6 dias (04 a 09/12/2026) |
| Pull requests entregues | 66 (24 na API, 42 no site) |
| Linhas adicionadas / removidas | +21.584 / −2.012 |
| Funcionalidades especificadas | 16 |
| Testes automatizados da API | de 74 (no 4º PR do sprint) para 195 |
| Integrações externas | 6 (MongoDB Atlas, Cloudinary, Asaas, Resend, Polygon Amoy via Alchemy, Vercel) |
| Custo de infraestrutura | R$ 0 (só planos gratuitos e de teste) |

## Índice

| # | Funcionalidade | Entrega | Pull requests |
| --- | --- | --- | --- |
| 001 | [Pente fino do MVP](001-pente-fino-mvp/spec.md) | 04/12 | api#1, #6, #8 · front#1, #7, #10, #20, #35 |
| 002 | [Marcos e Protagonistas](002-marcos-e-protagonistas/spec.md) | 04/12 e 09/12 | api#2, #3, #24 · front#2, #3, #4, #43 |
| 003 | [Selo de integridade em blockchain](003-selo-de-integridade/spec.md) | 04/12 | api#4, #5, #6 · front#5, #6 |
| 004 | [Financeiro e configuração fiscal](004-financeiro-e-fiscal/spec.md) | 04/12 | api#7, #8, #9 · front#8, #9, #10, #11 |
| 005 | [Contrato de cessão da atleta](005-contrato-de-cessao/spec.md) | 04/12 | api#10 · front#12 |
| 006 | [Pagamentos com o Asaas](006-pagamentos-asaas/spec.md) | 04/12 | api#11 · front#13 |
| 007 | [Autorizações de outras pessoas na imagem](007-autorizacoes-de-imagem/spec.md) | 04/12 e 06/12 | api#12, #17 · front#14, #25, #26, #27 |
| 008 | [Meu acervo da atleta](008-meu-acervo/spec.md) | 04/12 | api#13 · front#15 |
| 009 | [Licenciamento de ponta a ponta](009-licenciamento-ponta-a-ponta/spec.md) | 05/12 e 06/12 | api#15, #16 · front#23, #24 |
| 010 | [Atualizar o endereço do perfil](010-endereco-do-perfil/spec.md) | 05/12 | api#14 · front#19 |
| 011 | [Cidade natal e Mapa](011-mapa-cidade-natal/spec.md) | 06/12 | api#18 · front#28, #29, #30 |
| 012 | [Relatórios em PDF e Excel](012-relatorios/spec.md) | 06/12 | api#19 · front#31 |
| 013 | [SEO e presença digital](013-seo-e-presenca-digital/spec.md) | 05/12 a 07/12 | front#16, #17, #18, #21, #22, #33, #37 |
| 014 | [Legendas e créditos das fotos](014-legendas-e-creditos/spec.md) | 07/12 | api#21, #22 · front#34, #36 |
| 015 | [Novo nome: Acervo Carmen Brandão](015-nome-carmen-brandao/spec.md) | 07/12 | api#23 · front#38 a #42 |
| 016 | [Documentação do projeto](016-documentacao/spec.md) | 09/12 | api#25 e esta pasta |

`api#N` é `lucianedecastro/acervo-api#N`; `front#N` é `lucianedecastro/acervo-front#N`.

## Estrutura de cada funcionalidade

```
NNN-nome/
├── spec.md     o quê e por quê: contexto, histórias, requisitos (RF), regras (RN),
│               critérios de aceite (CA), fora do escopo, artigos da constituição
├── plano.md    como: decisões técnicas com alternativas descartadas, modelo de dados,
│               rotas, riscos, estratégia de testes, ordem de deploy
└── tarefas.md  execução: tarefas por fase, cada uma ligada a RF/RN/CA e ao PR
```

Os modelos para as próximas funcionalidades estão em [_modelos/](_modelos/).

## Práticas que o sprint consolidou

- **Rastreabilidade de ponta a ponta.** Requisito → critério de aceite → tarefa → pull request → teste automatizado.
- **API antes do site.** Cada PR do site diz de qual PR da API depende; a API é publicada primeiro.
- **Compatibilidade como regra.** Renomear não quebra nada: rotas antigas ficam, links ganham 301, status legados são convertidos, o prefixo do selo não muda.
- **Segurança testada.** Toda rota nova entra em `SecurityRulesTest` com o papel que pode acessá-la.
- **Decisões de produto com a pessoa, decisões técnicas com a agente.** A agente recomenda e a responsável decide quando a escolha muda o produto.
- **Custo zero.** Toda dependência nova é gratuita e de licença livre.

## Próximo sprint

As tarefas marcadas como pendentes nas specs 005, 006, 007 e 015 formam a base do próximo sprint: contrato e termo definitivos escritos por uma advogada, Asaas em produção, rateio entre várias atletas e ajuste do nome antigo em dados do banco.
