---
title: Perguntas frequentes e solução de problemas
description: "Respostas sobre a detecção do CAPod, as leituras de bateria, o monitoramento em segundo plano, os pop-ups, as configurações do dispositivo e o Pro."
permalink: /pt-br/faq
lang: pt-BR
translation_key: faq
source_hash: 8148c24196277402
---
# Perguntas frequentes e solução de problemas
{: #faq--troubleshooting }

## O CAPod não detecta meus AirPods
{: #not-detected }

1. Verifique se o **Modelo do dispositivo** no seu perfil é **Detectar automaticamente** ou exatamente o seu modelo. Com um modelo específico, o CAPod ignora transmissões de outros modelos.
2. Procure **Dispositivos sem correspondência** no painel e toque em **Exibir**. Se os seus AirPods aparecerem ali, o perfil não corresponde a eles. Se você não vir o cartão, desative **Ocultar dispositivos sem correspondência** nas configurações gerais.
3. Abra o estojo perto do telefone com os AirPods dentro.
4. Execute o **Solucionador de problemas** em **Configurações**, **Suporte**. Ele testa as opções de compatibilidade uma a uma, mantém a combinação que funciona e pode criar um perfil para um dispositivo que encontrar.
5. Reinicie o telefone. Às vezes o Bluetooth precisa recomeçar do zero.

Se nada aparecer, nem mesmo como dispositivo sem correspondência, os fones podem ser um clone que não transmite dados compatíveis, ou o Bluetooth do telefone pode não ser confiável. ROMs personalizadas são uma causa comum. [Entre em contato com o desenvolvedor](/pt-br/bugs#contact) informando os modelos do seu telefone e dos seus fones.

## Meus AirPods são detectados por um tempo e depois somem
{: #detection-stops }

Se funciona logo depois de reiniciar e depois para, geralmente a culpa é do Bluetooth do telefone. Execute o **Solucionador de problemas** ou teste você mesmo as **Opções de compatibilidade** nas configurações gerais.

Se só para enquanto o CAPod está em segundo plano, primeiro verifique se o seu perfil tem um **Dispositivo pareado**. Sem ele, o CAPod só atualiza enquanto o app está aberto. Veja [Monitoramento em segundo plano](/pt-br/setup#background). Se há um dispositivo pareado definido e o CAPod ainda assim para, é o Android ou o fabricante que está encerrando o app. Exclua o CAPod da otimização de bateria e consulte o [dontkillmyapp.com](https://dontkillmyapp.com) para o seu telefone.

## Por que a bateria só muda em passos de 10%?
{: #ten-percent-steps }

É tudo o que a transmissão pública contém. O CAPod mostra porcentagens exatas enquanto tem uma [conexão direta](/pt-br/compatibility#airpods-settings) com os AirPods, ou quando as [chaves](/pt-br/airpod-keys) dos seus AirPods estão no perfil.

## A bateria do estojo não atualiza
{: #case-battery }

O estojo informa a bateria por meio dos AirPods que estão dentro dele. Coloque pelo menos um AirPod no estojo e abra a tampa perto do telefone para obter uma leitura nova. Até lá, o CAPod mostra o último valor que recebeu.

## O CAPod mostra os AirPods de outra pessoa
{: #wrong-device }

Sem as chaves, o CAPod identifica os dispositivos pelo modelo e pela intensidade do sinal, então outro par do mesmo modelo por perto pode ser confundido com o seu. Adicione as [chaves](/pt-br/airpod-keys) ao perfil para que o CAPod identifique exatamente os seus AirPods, ou aumente a **Qualidade mínima do sinal** no perfil.

## Por que o CAPod precisa de acesso à localização?
{: #location }

Só no Android 11 ou mais antigo, em que o Android entrega resultados da varredura Bluetooth apenas a apps com acesso à localização. O CAPod não usa nem armazena a sua localização. No Android 12 ou mais recente, ele usa a permissão **Varredura Bluetooth** e não precisa de acesso à localização. Veja [Permissões](/pt-br/setup#permissions).

## Por que há uma notificação permanente?
{: #notification }

O Android exige uma enquanto um app roda em segundo plano. Quanto tempo o CAPod roda depende do seu perfil, e você pode ocultar a notificação com a **Notificação extra**. Veja [Monitoramento em segundo plano](/pt-br/setup#background).

## A Samsung diz que o CAPod gasta muita bateria
{: #samsung-battery }

A manutenção do dispositivo da Samsung marca todo app que tem um serviço em segundo plano, independentemente do quanto ele realmente gasta. Verifique o uso real em **Configurações**, **Bateria** no Android. Se o CAPod gastar muito, desative a **Conexão automática** nas configurações do dispositivo do perfil. O CAPod então só roda enquanto os seus AirPods estão conectados.

## A pausa automática é lenta ou só funciona com um AirPod
{: #autopause }

Sem a [conexão direta](/pt-br/compatibility#airpods-settings), o CAPod depende das transmissões, e muitos telefones acumulam as transmissões e as entregam em lotes. Ativar **Desativar processamento em lote por hardware** nas opções de compatibilidade faz o Android entregá-las na hora, com um pequeno custo de bateria.

Alguns AirPods só informam se estão no ouvido para o fone usado como microfone. Se a pausa só funciona com um fone específico, esse é o motivo. O **Modo de um só pod** nas configurações do dispositivo faz a reprodução e a pausa automáticas reagirem a um único fone.

## O pop-up não aparece
{: #popup }

- Ative **Mostrar pop-up da case** ou **Mostrar pop-up de conexão** nas **Configurações do dispositivo**. Os dois vêm desativados por padrão e requerem o Pro.
- Os pop-ups não aparecem enquanto o próprio CAPod está aberto.
- O CAPod precisa da permissão **Janela de Alerta do Sistema** (*Sobrepor a outros apps*).
- O perfil precisa de um [dispositivo pareado](/pt-br/setup#background) para que o CAPod rode em segundo plano.

Feche o pop-up com **Fechar**, tocando fora dele ou deslizando-o para baixo.

## As configurações do dispositivo mostram "Configurações avançadas indisponíveis"
{: #advanced-settings-unavailable }

O Bluetooth do seu telefone não oferece suporte à conexão direta de que essas configurações precisam. Uma atualização do sistema do fabricante pode adicioná-la. Veja [Configurações dos AirPods](/pt-br/compatibility#airpods-settings).

Se as configurações não aparecem mesmo com o telefone tendo suporte, verifique se os AirPods estão conectados nas configurações de Bluetooth do Android e definidos como **Dispositivo pareado** no perfil, e então espere alguns segundos depois de abrir o estojo.

## O CAPod consegue conectar meus AirPods?
{: #connect }

O pareamento é feito nas configurações de Bluetooth do Android. Depois que os AirPods estão pareados, a **Conexão automática** nas configurações do dispositivo pede ao Android que os conecte quando estão por perto. O Android 12 ou mais recente restringe isso, então pode não funcionar em todos os telefones.

## O que o Pro inclui?
{: #pro }

Gratuito: bateria, estado de carregamento e uso no ouvido, conexão automática, troca do modo de controle de ruído, consciência de conversa, a notificação de bateria e o ícone na barra de status, e um dispositivo no painel.

O Pro libera:

- Pop-up do estojo e pop-up de conexão
- Reprodução automática, pausa automática e iniciar música ao usar
- Notificação de carregamento concluído e lembrete de bateria do estojo
- Widget de bateria, widget de controle de ruído e bloco nas Configurações rápidas
- Controles de pressão, volume do som de confirmação, seleção de microfone, o ciclo de pressão longa e **Permitir modo Desligado**
- Detecção de sono e ações da consciência de conversa
- Temas e cores
- Mais de um dispositivo no painel

No Google Play, o Pro é uma compra ou uma assinatura. A versão FOSS do GitHub, F-Droid e IzzyOnDroid libera o Pro por meio de **Patrocinador do desenvolvimento**, por exemplo quando os pagamentos do Google Play não estão disponíveis no seu país.

O Pro não faz funcionar um recurso que os seus fones ou o seu telefone não suportam. Verifique primeiro se a detecção funciona com a versão gratuita. Você pode pedir um reembolso pelo Google Play; se ele será concedido depende da [política de reembolso do Google Play](https://support.google.com/googleplay/answer/2479637).

## O CAPod consegue saber se os AirPods são originais?
{: #genuine }

Não. Um clone que envia os mesmos dados que AirPods originais parece idêntico. Veja [Clones](/pt-br/compatibility#clones).
