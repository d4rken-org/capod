---
title: Compatibilidade
description: "Quais modelos de AirPods e Beats o CAPod reconhece e o que cada recurso exige dos seus fones e do seu telefone."
permalink: /pt-br/compatibility
lang: pt-BR
translation_key: compatibility
source_hash: 8f1088d5db3b2ec8
---
# Compatibilidade
{: #compatibility }

Se um recurso funciona ou não depende de mais do que o modelo. O CAPod obtém as informações de três formas, e cada uma exige um pouco mais que a anterior.

## Bateria e status
{: #battery-and-status }

AirPods e Beats transmitem o seu status para todos os telefones próximos. Dependendo do modelo, isso inclui níveis de bateria, estado de carregamento, a tampa do estojo e se estão no ouvido. O CAPod lê essas transmissões em todos os modelos listados abaixo. Eles não precisam estar pareados com o seu telefone, mas o CAPod só atualiza enquanto o app está aberto, a menos que o seu perfil tenha um [dispositivo pareado](/pt-br/setup#background).

A transmissão pública informa a bateria em passos de 10%. Com as [chaves](/pt-br/airpod-keys) dos seus AirPods, o CAPod descriptografa a parte privada e mostra porcentagens exatas. Uma [conexão direta](#airpods-settings) também dá porcentagens exatas.

## Recursos em segundo plano
{: #background-features }

Reprodução e pausa automáticas, pop-ups, conexão automática, a notificação de carregamento concluído e o lembrete de bateria do estojo precisam de fones pareados com o seu telefone e definidos como **Dispositivo pareado** no seu perfil. Veja [Configuração](/pt-br/setup#profile).

A detecção de uso no ouvido depende dos fones. Alguns AirPods só informam se estão no ouvido para o fone usado como microfone. O **Modo de um só pod** nas configurações do dispositivo faz a reprodução e a pausa automáticas reagirem a um único fone.

## Configurações dos AirPods
{: #airpods-settings }

Alterar o controle de ruído, os controles de pressão e outras configurações exige uma conexão Bluetooth direta com os AirPods. O Android só oferece suporte a essa conexão desde uma correção que o Google lançou em março de 2026:

- O Android 17 e as ROMs baseadas nele devem funcionar.
- No Android 16, depende da atualização do fabricante. Os telefones Pixel a receberam com a atualização de abril de 2026.
- Versões mais antigas não têm a correção.

Se o seu telefone não a tiver, as **Configurações do dispositivo** mostram **Configurações avançadas indisponíveis**. Bateria, pop-ups, widgets e reprodução e pausa automáticas continuam funcionando. O [rastreador de compatibilidade](https://github.com/d4rken-org/capod/issues/538) reúne quais telefones e ROMs funcionam; você pode adicionar o seu lá.

O CAPod só mostra as configurações que o seu modelo suporta. Os AirPods Pro 2 e 3 têm a maioria. O equalizador precisa de um firmware recente dos AirPods. Atualizações de firmware não estão disponíveis no Android, então instale-as a partir de um iPhone, iPad ou Mac.

Com uma conexão direta, o CAPod também lê as chaves dos AirPods e as salva no perfil, então você não precisa extraí-las por conta própria.

## Modelos compatíveis
{: #models }

Escolha o modelo em **Modelo do dispositivo** no seu perfil.

**AirPods:** AirPods (Gen 1), AirPods (Gen 2), AirPods (Gen 3), AirPods (Gen 4), AirPods (Gen 4 ANC), AirPods (Gen 5), AirPods (Gen 5 Wireless Case)

**AirPods Pro:** AirPods Pro, AirPods Pro 2, AirPods Pro 2 USB-C, AirPods Pro 3

**AirPods Max:** AirPods Max, AirPods Max USB-C, AirPods Max 2

**Beats:** Beats 360, Beats Fit Pro, Beats Flex, Beats Solo 3, Beats Solo 4, Beats Solo Buds, Beats Solo Pro, Beats Studio 3, Beats Studio Buds, Beats Studio Buds+, Beats Studio Pro, Beats X, Power Beats 3, Power Beats 4, Power Beats Fit, Power Beats Pro, Power Beats Pro 2

O seu modelo não está na lista ou o CAPod o mostra como desconhecido? [Entre em contato com o desenvolvedor](/pt-br/bugs#contact) informando o nome do modelo. Novos modelos geralmente podem ser adicionados quando há alguns dados deles.

## Clones
{: #clones }

Alguns clones transmitem os mesmos dados que AirPods originais. O CAPod os lista como modelos terminados com um ponto de interrogação, por exemplo **AirPods Pro?**. Não dá para saber de antemão se um clone vai funcionar; muitos clones baratos não transmitem nada que o CAPod consiga ler.

O CAPod não consegue saber se os AirPods são originais. Um clone que envia exatamente os mesmos dados parece igual.
