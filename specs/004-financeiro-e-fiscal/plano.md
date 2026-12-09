# 004 — Financeiro e configuração fiscal: plano técnico

## Abordagem

Centralizar os status financeiros num único lugar, filtrar os cálculos por "pago", fechar a rota de cobrança para a curadoria e dar à configuração fiscal um padrão e exceções por atleta, usando um campo que o cálculo já lia mas nenhuma tela preenchia.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Classe `StatusFinanceiro` com os nomes e a regra "conta como pago" | Comparar strings em cada serviço | Um só lugar para status legados e novos. |
| Exceção gravada em `Atleta.percentualRepasse` | Coleção nova de exceções | O cálculo do licenciamento já usava esse campo. |
| API em fração (0.9); tela em pontos percentuais | Percentual inteiro na API | Mesmo formato da regra global. |
| Na tela, só o percentual da atleta é editável; o da plataforma é calculado | Dois campos livres | Impossível não somar 100%. |
| Título do item buscado numa consulta por lista | Uma consulta por venda | Evita N+1 no extrato. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET /configuracoes/fiscal` | ADMIN | Padrão 85/15 quando vazio |
| `PUT /configuracoes/fiscal` | ADMIN | Recusa soma diferente de 100% |
| `GET`, `PUT`, `DELETE /configuracoes/fiscal/excecoes/{atletaId}` | ADMIN | Divisão própria |
| `POST /licenciamento/efetivar` | ADMIN | Antes aberto a atletas |
| `GET /licenciamento/extrato/consolidado/{atletaId}` | ADMIN ou a própria atleta | Extrato |

## Site

- Meu extrato com cartões "Recebido" e "A receber".
- Nova tela de Configuração fiscal com controle deslizante, barra da divisão, exemplo ao vivo ("numa licença de R$ 250 a atleta recebe R$ 200,00") e lista de exceções.
- Componente `SeletorAtleta` (busca sem acento) em Extratos e Vendas.

## Riscos e mitigação

- **Dados de teste antigos com status fora do padrão.** Mitigação: `CONCLUIDA` e `APROVADO` tratados como pagos, com teste.

## Estratégia de testes

- `DashboardFinanceiroTest`: saldo só com pagas, incluindo o status legado.
- `ConfiguracaoFiscalExcecoesTest`: definir, remover, listar em ordem alfabética.
- `SecurityRulesTest`: 403 da atleta em efetivar, acesso ao próprio extrato.

## Ordem de entrega

API (acervo-api#7, #8, #9) antes do site (acervo-front#8, #9, #10, #11).
