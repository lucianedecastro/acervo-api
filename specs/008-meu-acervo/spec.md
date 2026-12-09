# 008 — Meu acervo da atleta: especificação

- **Status:** entregue em 04/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Só a curadoria cadastrava itens. As atletas guardam fotos, recortes, credenciais e objetos que ninguém mais tem, mas não havia como elas contribuírem. E a curadoria não tinha uma tela única para ver todos os itens e os que esperam análise.

## Histórias de usuária

- Como **atleta**, quero cadastrar itens do meu acervo pessoal, com imagens e legenda, e enviar para a curadoria.
- Como **atleta**, quero dizer que quero licenciar um item, sabendo que isso depende do contrato validado.
- Como **curadora**, quero ver todos os itens, filtrar os que aguardam análise e publicar.

## Requisitos funcionais

- **RF-01.** A atleta lista, vê, cria, edita, sobe imagens, envia e apaga os próprios itens em rascunho.
- **RF-02.** Ao enviar, o item vai para `EM_ANALISE_JURIDICA`, mostrado como "Aguardando análise".
- **RF-03.** A atleta marca o desejo de licenciar.
- **RF-04.** A curadoria tem a página Acervo com todos os itens, filtro por situação, busca por título ou atleta, revisão, publicação e imagens.
- **RF-05.** A página do admin abre em "Aguardando análise" quando há envios.

## Regras de negócio

- **RN-01.** Item criado pela atleta nasce `RASCUNHO`, com ela como titular, sem curador, sem preço e sem domínio público, mesmo que a requisição diga outra coisa.
- **RN-02.** Só é possível enviar com ao menos uma imagem.
- **RN-03.** Depois de enviado, só a curadoria altera o item.
- **RN-04.** Só a curadoria publica (constituição, Artigo 3).
- **RN-05.** O desejo de licenciar não dispensa o contrato validado (spec 005).

## Critérios de aceite

- **CA-01.** Dada uma atleta que envia `status=PUBLICADO` na criação, então o item é gravado como `RASCUNHO`.
- **CA-02.** Dada uma atleta, quando ela tenta abrir o item de outra atleta, então recebe erro.
- **CA-03.** Dado um item sem imagem, quando a atleta tenta enviar, então a API recusa.
- **CA-04.** Dado um item enviado, quando a atleta tenta editar, então a API recusa.

## Fora do escopo

- Publicação automática.

## Princípios da constituição envolvidos

- Artigo 3 (a atleta contribui, só a curadoria publica).
