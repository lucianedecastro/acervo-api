# 007 — Autorizações de outras pessoas na imagem: especificação

- **Status:** entregue em 04/12/2026, ampliada em 06/12/2026 (memorial incluído e níveis de uso)
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Uma foto de jogo raramente mostra só a titular: aparecem adversárias, companheiras de equipe, árbitras e público. A imagem é delas também. O Acervo precisava registrar quem aparece em cada item e até onde cada pessoa autoriza o uso, sem tirar nada do memorial.

## Histórias de usuária

- Como **atleta titular**, quero dizer quem aparece nas minhas imagens e enviar o termo de anuência de cada pessoa.
- Como **pessoa retratada**, quero autorizar só o uso em pesquisa, ou até o editorial, ou todos os usos, e decidir se entro no rateio.
- Como **curadora**, quero conferir os termos e saber, item por item, para que tipo de uso ele pode ser licenciado.

## Requisitos funcionais

- **RF-01.** Todo item não arquivado, memorial inclusive, registra se há outras pessoas e quem são (atleta do Acervo, nome escrito ou pessoa não identificada).
- **RF-02.** Cada pessoa tem status `PENDENTE` → `AGUARDANDO_VALIDACAO` → `AUTORIZADA` ou `RECUSADA`, e `AUTORIZADA` → `REVOGADA`.
- **RF-03.** A titular ou a curadoria envia o termo de anuência assinado; a curadoria confere a assinatura.
- **RF-04.** Ao autorizar, a curadoria marca o nível (pesquisa, editorial ou comercial, cumulativos) e se a pessoa aceita entrar no rateio.
- **RF-05.** A simulação, o pedido e a cobrança de uma licença barram o uso comercial sem todas as autorizações.
- **RF-06.** A curadoria chega às autorizações de um item a partir do próprio item e por busca com sugestões.

## Regras de negócio

- **RN-01.** Nada sai do ar por falta de autorização. Memória e pesquisa seguem abertas.
- **RN-02.** Sem a anuência de todas, só licenças editoriais, educativas, culturais ou de pesquisa.
- **RN-03.** Uso comercial exige que todas as pessoas tenham autorizado todos os usos.
- **RN-04.** Pessoa não identificada nunca autoriza; o item fica, no máximo, editorial.
- **RN-05.** Autorizações dadas antes dos níveis valem para todos os usos.
- **RN-06.** Recusas e revogações são registradas e respeitadas; a revogação vale para licenças futuras.

## Critérios de aceite

- **CA-01.** Dado um item com uma pessoa não identificada, quando alguém pede licença comercial, então a API recusa com o motivo.
- **CA-02.** Dado um item de memória, quando a titular declara quem aparece, então o item continua público.
- **CA-03.** Dadas duas pessoas, uma com nível editorial e outra comercial, quando alguém pede uso comercial, então é recusado.

## Fora do escopo

- Dividir o pagamento entre as pessoas que aceitaram o rateio (fica só registrado).
- Texto definitivo do termo de anuência (revisão jurídica).

## Princípios da constituição envolvidos

- Artigo 1 (memória antes de mercado), Artigo 4 (quem aparece na imagem decide) e Artigo 5 (termos privados, decisões no log).
