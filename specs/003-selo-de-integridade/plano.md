# 003 — Selo de integridade em blockchain: plano técnico

## Abordagem

Reescrever o envio da transação no `BlockchainService` (web3j) para a Polygon Amoy: taxas atuais, espera pela confirmação com tempo limite e hash determinístico que qualquer pessoa consegue recalcular.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Hash `SHA-256("acervo-carmen-lydia:selo:v1\|ENTIDADE\|id\|hashArquivo")`, gravado como 32 bytes | Hash com horário de registro | O horário não era salvo; sem ele, ninguém reproduzia o hash. |
| Taxas EIP-1559 da rede (piso de 30 gwei) e gas estimado (~26 mil) | `DefaultGasProvider` (4,1 gwei / 9 milhões) | A Polygon recusava o padrão. |
| Esperar a confirmação até 60 s e, se não vier, devolver `PENDENTE` com o txHash | Ler o recibo logo após o envio | O recibo quase nunca existia ainda, então dava "não minerada" mesmo com a transação paga. |
| Rede configurável por variáveis, com padrão Amoy | Rede fixa no código | Permite trocar para a rede principal sem mudar código. |
| Recusar chave privada que não tenha 64 caracteres hexadecimais | Aceitar qualquer texto | O web3j aceitava o endereço como chave e passava a usar outra carteira, sem saldo. |
| Hash da foto existente calculado a partir do original no Cloudinary (URL sem transformação) | Pedir novo upload | O original não tem marca d'água e a foto não muda. |

## Modelo de dados

- `ItemAcervo`: `statusBlockchain`, `blockchainContentHash`, hash registrado, rede, link do explorador, `publicId` da foto selada.

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `POST /acervo/{id}/registrar-blockchain` | ADMIN | Registrar ou conferir o selo |
| `POST /acervo/{id}/gerar-hash` | ADMIN | Hash da foto já existente (409 se já selado) |
| `GET /acervo/admin/selo/status` | ADMIN | Servidor conectado à blockchain? |

## Site

- Painel "Selo de autenticidade" na edição do item (situação, botões, link, aviso de variáveis ausentes).
- Bloco público "Selo de autenticidade" com "Como conferir".

## Riscos e mitigação

- **Carteira sem saldo de teste.** Mitigação: mensagem legível ("sem saldo") e guia para pegar POL de teste num faucet.
- **Rede fora do ar na validação de um contrato.** Mitigação: o contrato fica validado e o status do selo registra o que aconteceu.

## Estratégia de testes

- `BlockchainServiceTest` com rede simulada, conferindo a transação assinada e a recusa de chave inválida.
- `ItemAcervoSeloServiceTest`: fluxo do item, hash congelado, SHA-256 de valor conhecido.
- Suíte: 74 → 83 testes ao longo dos três PRs.

## Ordem de entrega

API (acervo-api#4, #5, #6) antes do site (acervo-front#5, #6).
