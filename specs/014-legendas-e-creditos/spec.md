# 014 — Legendas e créditos das fotos: especificação

- **Status:** entregue em 07/12/2026
- **Responsável pelo produto:** Luciane de Castro
- **Agente:** Claude (Anthropic)

## Contexto e problema

Um acervo de memória precisa dizer o que cada foto mostra e quem a fez. As legendas das fotos das atletas nunca eram salvas (o upload gravava a legenda vazia e não havia rota para editá-la), não existia campo de crédito, e na modalidade a legenda da foto de destaque era ignorada. Editar uma modalidade ainda apagava a galeria dela.

## Histórias de usuária

- Como **curadora**, quero escrever a legenda e o crédito de cada foto de perfil e de destaque.
- Como **visitante**, quero saber quem fez cada foto.
- Como **fotógrafa**, quero ver meu crédito junto da minha foto.

## Requisitos funcionais

- **RF-01.** Fotos de perfil e de destaque da atleta têm legenda e crédito editáveis.
- **RF-02.** A foto de destaque da modalidade tem legenda e crédito salvos.
- **RF-03.** O perfil, a página Atletas, a Home e a página da modalidade mostram legenda e crédito.
- **RF-04.** Ao editar, as caixas aparecem preenchidas com os valores da foto atual.

## Regras de negócio

- **RN-01.** Nenhum texto é preenchido automaticamente; os registros antigos ficam como estão.
- **RN-02.** Campo vazio apaga; campo ausente mantém.
- **RN-03.** Legenda e crédito vêm sempre da foto que está sendo exibida (destaque ou, se não houver, perfil).

## Critérios de aceite

- **CA-01.** Dada uma legenda salva, quando a curadoria reabre o formulário, então ela aparece preenchida.
- **CA-02.** Dada uma modalidade com galeria, quando a curadoria edita só a legenda, então a galeria continua inteira.

## Princípios da constituição envolvidos

- Artigo 7 (nada muda nos registros existentes) e Artigo 9 (descrições das imagens).
