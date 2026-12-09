# 009 — Licenciamento de ponta a ponta: especificação

- **Status:** entregue em 05/12/2026; testado de ponta a ponta no sandbox em 05 e 06/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O ciclo do licenciamento não fechava. Quando um pagamento caía no Asaas, só a transação era atualizada: a licença ficava parada, ninguém recebia o arquivo e a curadoria não sabia de nada. Na página do item, o botão "Solicitar original" não fazia nada.

A responsável pelo produto escolheu o fluxo "pedido com análise da curadoria": a compradora pede, a curadoria avalia o uso e define o valor, e o resto é automático.

## Histórias de usuária

- Como **compradora**, quero pedir a licença de um item sem criar conta e receber o original por e-mail depois de pagar.
- Como **curadora**, quero ler o uso pretendido, aprovar com valor e prazo ou negar com cuidado.
- Como **atleta**, quero receber minha parte assim que a compradora pagar.

## Requisitos funcionais

- **RF-01.** Na página de um item disponível para licenciamento, a visitante preenche nome, CPF ou CNPJ, e-mail, tipo de uso, descrição e aceite dos termos.
- **RF-02.** O pedido nasce `SOLICITADO`; a compradora e a curadoria recebem e-mail.
- **RF-03.** A curadoria aprova com valor e prazo em meses: o sistema cria a cobrança no Asaas com o split da atleta e envia o link de pagamento (`AGUARDANDO_PAGAMENTO`). Ou nega, com motivo opcional (`NEGADO`).
- **RF-04.** Confirmado o pagamento, a licença vira `APROVADO`, com validade, e a compradora recebe um link secreto de download; a curadoria recebe aviso; a licença recebe o selo em segundo plano.
- **RF-05.** O link de download vale 30 dias e até 20 acessos, e cada download usa um endereço assinado que expira em 1 hora.
- **RF-06.** A curadoria reenvia o link de download.
- **RF-07.** Licenças antigas, de uma versão anterior, continuam aparecendo na lista sem quebrá-la.

## Regras de negócio

- **RN-01.** Uso comercial sem autorização de todas as pessoas da imagem é barrado já no pedido (spec 007).
- **RN-02.** O pós-pagamento é idempotente: o mesmo aviso duas vezes não gera duas licenças nem dois e-mails.
- **RN-03.** Uma falha no pós-pagamento nunca derruba o webhook.
- **RN-04.** Só o hash do token de download fica no banco.
- **RN-05.** Proteção contra robôs: campo-isca e limite de 30 pedidos por hora.

## Critérios de aceite

- **CA-01.** Dado um pedido aprovado e pago, quando o webhook chega duas vezes, então só uma licença e um e-mail são gerados.
- **CA-02.** Dado um link com 20 acessos, quando a compradora tenta o 21º, então é recusado.
- **CA-03.** Dado um formulário com o campo-isca preenchido, então o pedido é descartado.
- **CA-04.** Dada uma licença gravada com o status antigo `PENDENTE`, quando a curadoria abre Pedidos, então a lista carrega e mostra "Registro antigo".

## Fora do escopo

- Compra automática sem análise da curadoria.
- Pagamento com dinheiro real (spec 006).

## Princípios da constituição envolvidos

- Artigo 3 (dinheiro direto para a atleta), Artigo 4 (bloqueio comercial), Artigo 5 (token com hash, links temporários) e Artigo 7 (status legados).
