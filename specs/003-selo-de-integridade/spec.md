# 003 — Selo de integridade em blockchain: especificação

- **Status:** entregue em 04/12/2026 (primeiro selo em produção: item Vasco 2001)
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O Acervo prometia um "selo" que provasse que uma imagem, um contrato ou uma licença não foram alterados. O código existia, mas o selo nunca funcionava: as transações eram recusadas pela rede, o recibo era lido antes da confirmação, e o hash incluía um horário que não era salvo, então ninguém conseguia conferir.

## Histórias de usuária

- Como **visitante**, quero conferir por conta própria que a imagem de um item é a mesma registrada numa data.
- Como **curadora**, quero selar um item, ver se o selo foi confirmado e tentar de novo sem pagar outra transação.

## Requisitos funcionais

- **RF-01.** O sistema grava em blockchain um resumo (hash) público e determinístico de um item, contrato ou licença.
- **RF-02.** O status do selo segue `NAO_REGISTRADO` → `PENDENTE` → `REGISTRADO`, ou `FALHA_REGISTRO`.
- **RF-03.** Em `PENDENTE`, pedir o selo de novo só consulta a confirmação, sem reenviar.
- **RF-04.** A página pública do item mostra o selo confirmado, o link do explorador e como conferir (hashes e fórmula).
- **RF-05.** Itens com foto anterior ao cálculo de hash podem ter o hash gerado a partir da foto original.
- **RF-06.** O admin vê se o servidor está conectado à blockchain.

## Regras de negócio

- **RN-01.** Selo não é pagamento nem NFT: é prova de integridade.
- **RN-02.** Depois de selado, o hash do item fica congelado, mesmo que a foto de destaque mude.
- **RN-03.** Só rede de teste gratuita (Polygon Amoy) no MVP.
- **RN-04.** Falha no selo não pode derrubar outro fluxo (validação jurídica, licenciamento).

## Critérios de aceite

- **CA-01.** Dado um item com hash, quando a curadoria registra o selo e a rede confirma, então o status vira `REGISTRADO` com link para o explorador.
- **CA-02.** Dada uma rede lenta, quando passam 60 s sem confirmação, então o status fica `PENDENTE` com o txHash, sem marcar falha.
- **CA-03.** Dado o endereço da carteira colado no lugar da chave privada, quando a API sobe, então o selo fica indisponível com aviso claro, em vez de usar uma carteira errada.

## Fora do escopo

- Rede principal da Polygon (exige custo real).
- Nova tentativa automática e selo em lote (ficam para depois).

## Princípios da constituição envolvidos

- Artigo 6 (custo zero) e Artigo 7 (o prefixo do hash nunca muda, para os selos antigos seguirem verificáveis).
