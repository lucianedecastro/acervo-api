# 004 — Financeiro e configuração fiscal: especificação

- **Status:** entregue em 04/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Um diagnóstico do módulo financeiro, organizado em prioridades P0, P1 e P2, mostrou que o saldo da atleta somava vendas pendentes, canceladas e com erro; que qualquer atleta podia gerar uma cobrança em nome de outra; que a tela de configuração fiscal quebrava no primeiro acesso; e que as telas mostravam IDs do banco no lugar de nomes. Esta spec cobre o P0 e as melhorias de uso que vieram junto.

## Histórias de usuária

- Como **atleta**, quero ver separado o que já recebi e o que ainda está para receber.
- Como **curadora**, quero definir a divisão padrão do valor e exceções para atletas específicas.
- Como **curadora**, quero escolher a atleta pelo nome em Extratos e Vendas, sem copiar IDs.

## Requisitos funcionais

- **RF-01.** Saldo, faturamento e extratos contam só vendas pagas.
- **RF-02.** Sem configuração salva, o sistema usa a divisão padrão de 85% para a atleta e 15% para a plataforma.
- **RF-03.** A curadoria define uma divisão própria por atleta e pode removê-la.
- **RF-04.** Cada venda grava a divisão realmente aplicada, e não a regra de hoje.
- **RF-05.** Status financeiros aparecem com nomes legíveis (Aguardando pagamento, Pago, Cancelado, Erro na cobrança).
- **RF-06.** Listas de vendas e extratos mostram o nome da atleta e o título do item.

## Regras de negócio

- **RN-01.** A soma de repasse e comissão é sempre 100%.
- **RN-02.** Gerar cobrança é ação exclusiva da curadoria.
- **RN-03.** Vendas antigas com status `CONCLUIDA` ou `APROVADO` (dados de teste) contam como pagas.

## Critérios de aceite

- **CA-01.** Dada uma venda pendente, quando a atleta abre o extrato, então ela aparece em "A receber" e não em "Recebido".
- **CA-02.** Dada uma atleta logada, quando ela chama `POST /licenciamento/efetivar`, então recebe 403.
- **CA-03.** Dado o primeiro acesso à configuração fiscal, quando a curadoria abre a tela, então vê 85/15 e um aviso de que é o padrão.
- **CA-04.** Dada uma exceção de 90% para uma atleta, quando uma licença dela é gerada, então a venda grava 90/10.

## Fora do escopo

- Integração real com o gateway de pagamento (spec 006).
- Divisão do valor entre várias atletas de um mesmo item.

## Princípios da constituição envolvidos

- Artigo 3 (a atleta recebe a parte combinada) e Artigo 5 (só a curadoria gera cobrança).
