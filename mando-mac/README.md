# Mando para Mac

Mini app con el aspecto de la Calculadora para manejar la tele desde el Mac, por adb.

```bash
sh mando-mac/build.sh instalar && open /Applications/Mando.app
```

| Teclado | En la tele |
|---|---|
| Flechas, Intro, Esc | moverse, OK, atrás |
| Espacio | reproducir o pausar |
| `+` `-` `S` | volumen y silencio |
| `H` `M` | inicio, menú |
| `Y` `P` `T` `W` | YouTube, PS5, antena, Wii |
| `/` | escribir texto (en YouTube, busca directamente) |

- **La IP** sale de `.tv-ip`. Si la tele no contesta ahí, la app la busca en la red de casa,
  comprueba que es este modelo y corrige el archivo.
- **Las teclas** se escriben en el receptor de infrarrojos (`/dev/input/event0`) por una sesión de adb
  siempre abierta: 61 ms por pulsación, contra unos 900 de `input keyevent`.
- **Los códigos** son de esta tele: avanzar es 159, el 208 no hace nada.
- **Apagar:** sin probar. Si la tele pierde la wifi al apagarse, el mando no puede encenderla.
- **El icono** se dibuja en `icono.swift` al compilar.
