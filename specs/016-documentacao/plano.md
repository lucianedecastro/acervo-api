# 016 — Documentação do projeto: plano técnico

## Abordagem

O README nasce do código (pacotes, controllers, `application.yml`, `Dockerfile`, CI) e da documentação geral do projeto. A pasta `specs/` é reconstruída a partir dos pull requests dos dois repositórios, agrupados por funcionalidade.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| `specs/` dentro do repositório da API | Documento externo | Specs versionadas junto do código, como pede o SDD. |
| Uma pasta por funcionalidade com `spec.md`, `plano.md` e `tarefas.md` | Um documento único | Separa o quê, o como e a execução. |
| Numeração `NNN-nome` em ordem de entrega | Ordem alfabética | Mostra a sequência do sprint. |
| Variáveis listadas a partir dos `${...}` do código | Copiar do painel do Render | Garante que só os nomes aparecem. |

## Estratégia de verificação

- Conferir cada rota citada contra os `@*Mapping` dos controllers.
- Conferir cada PR citado contra `gh pr list --state merged` dos dois repositórios.

## Ordem de entrega

Só documentação; pode ser publicada a qualquer momento.
