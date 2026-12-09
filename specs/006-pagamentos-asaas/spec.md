# 006 — Pagamentos com o Asaas: especificação

- **Status:** entregue em 04/12/2026, em sandbox (sem dinheiro real)
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O licenciamento precisa cobrar a compradora e mandar a parte da atleta direto para a conta dela. A integração com o Asaas existia, mas não distinguia sandbox de produção, não registrava a tarifa do gateway e os números do financeiro não fechavam com o que o Asaas realmente pagava.

## Histórias de usuária

- Como **curadora**, quero gerar a cobrança de uma licença e acompanhar se foi paga, sem abrir o painel do Asaas.
- Como **curadora**, quero ligar a carteira Asaas de cada atleta, para o repasse cair direto na conta dela.
- Como **responsável pelo produto**, quero testar tudo sem dinheiro real antes de abrir o licenciamento.

## Requisitos funcionais

- **RF-01.** A API usa o sandbox do Asaas por padrão; produção só com URL e chave de produção explícitas.
- **RF-02.** Cada venda registra o status do gateway, a tarifa, o valor líquido da plataforma e o erro, se houver.
- **RF-03.** O status do Asaas é traduzido para o status financeiro do Acervo, inclusive vencido e cobrança apagada.
- **RF-04.** A curadoria sincroniza uma venda com o Asaas e, só no sandbox, simula o pagamento.
- **RF-05.** Uma faixa de prontidão mostra o ambiente, se há chave e se o webhook está configurado.
- **RF-06.** A curadoria liga a walletId da atleta ou cria uma subconta.

## Regras de negócio

- **RN-01.** O repasse da atleta é fixo; a tarifa do Asaas sai da parte da plataforma.
- **RN-02.** Faturado = repasse + tarifa + plataforma, sempre.
- **RN-03.** A cobrança exige nome e CPF/CNPJ da compradora.

## Critérios de aceite

- **CA-01.** Dada uma licença de R$ 100 com líquido de R$ 98,01 no Asaas e repasse de 85%, então a tarifa é R$ 1,99 e a plataforma fica com R$ 13,01.
- **CA-02.** Dada a ausência de chave, quando a curadoria tenta cobrar, então recebe um aviso claro.
- **CA-03.** Dado o ambiente de produção, quando alguém tenta simular pagamento, então a API recusa.

## Fora do escopo

- Ativar produção (depende do contrato definitivo).
- Dividir o pagamento entre várias atletas de um item.

## Princípios da constituição envolvidos

- Artigo 3 (dinheiro direto para a atleta) e Artigo 6 (sandbox gratuito).
