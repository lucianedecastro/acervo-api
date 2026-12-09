# 011 — Cidade natal e Mapa das atletas: especificação

- **Status:** entregue em 06/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

O Acervo quer mostrar que as atletas vêm do país inteiro, não só dos grandes centros, e ajudar pesquisadoras a encontrar atletas por região. Não havia nenhum dado de origem das atletas.

## Histórias de usuária

- Como **visitante**, quero ver num mapa de onde vêm as atletas e filtrar por estado.
- Como **curadora** ou **atleta**, quero informar a cidade natal escolhendo de uma lista oficial.
- Como **pessoa que usa leitor de tela**, quero a mesma informação do mapa em texto.

## Requisitos funcionais

- **RF-01.** A atleta tem cidade natal com estado, cidade, código IBGE, latitude e longitude.
- **RF-02.** Curadoria e atleta escolhem estado e cidade em caixas encadeadas, a partir da lista oficial do IBGE.
- **RF-03.** O perfil público mostra "Nasceu em Cidade, UF" e um mapinha.
- **RF-04.** A página `/mapa` mostra um ponto por cidade, que cresce com o número de atletas; o clique lista as atletas; há filtro por estado e lista em texto por cidade.
- **RF-05.** No Distrito Federal, a lista inclui as regiões administrativas (Ceilândia, Taguatinga etc.), além de Brasília.

## Regras de negócio

- **RN-01.** Só atletas publicáveis aparecem no mapa, e sem biografia na resposta.
- **RN-02.** Campo nulo mantém a cidade atual; objeto sem estado ou cidade apaga.
- **RN-03.** Nenhum serviço externo pago de mapas.

## Critérios de aceite

- **CA-01.** Dado o filtro SC, quando a visitante abre o mapa, então só aparecem cidades de Santa Catarina, com o estado enquadrado.
- **CA-02.** Dada uma atleta de Ceilândia, quando a curadoria abre o formulário, então a opção certa vem marcada.
- **CA-03.** Dada uma cidade importada sem coordenadas, então o site acha o ponto pelo nome na lista do IBGE.

## Princípios da constituição envolvidos

- Artigo 2 (todas as atletas, de todo lugar, com o mesmo peso), Artigo 6 (mapa sem custo) e Artigo 9 (equivalente em texto).
