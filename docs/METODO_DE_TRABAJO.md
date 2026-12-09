# Método de trabajo: InstaGlass v2 (módulo multi-feature)

Documento para trabajar en local. Objetivo: pasar de "un módulo que solo hace la barra" a "un módulo con varias features", sin romper la barra de cristal que ya funciona.

---

## 0. Decisiones pendientes (bloquean la Fase 0)

| # | Decisión | Opciones | Recomendación |
|---|----------|----------|---------------|
| 1 | Licencia | **A.** Repo nuevo GPL-3.0 · **B.** InstaGlass pasa a GPL-3.0 · **C.** Seguir MIT y reescribir todo | A, o C si no quieres tocar la licencia |
| 2 | Dónde vive | Mismo repo (rama `v2`) · repo nuevo | Rama `v2` si es C; repo nuevo si es A |

**Por qué importa:** Purrfect (y SnapEnhance, de donde viene) es GPL-3.0. Cualquier código copiado o adaptado obliga a que el resultado sea GPL-3.0 con fuente publicada. InstaGlass hoy es MIT. Con la opción C, Purrfect solo se usa como **mapa** (qué clase conviene enganchar), sin copiar líneas.

**Regla de oro hasta decidir:** no pegar código de Purrfect en este repo.

---

## 1. Alcance

### Sí entra
- **Descargas**: posts, reels, historias, foto de perfil, miniaturas. Carpeta por usuario, timestamp, ruta personalizada. Uso personal.
- **Limpieza**: anuncios, analytics, sugerencias (feed, DMs, perfil), parámetros de rastreo en links.
- **Navegación**: ocultar o reordenar tabs, tab inicial.
- **Sin distracciones**: ocultar Reels, Explore, feed, etc.
- **Extras**: formato de fecha, copiar comentarios y bio, desactivar doble tap, abrir links fuera, no guardar búsquedas, sin autoplay.
- **Privacidad propia**: no enviar "visto" ni "escribiendo".

### No entra
Saltar controles de privacidad de otras personas:
- captura de pantalla sin aviso o bypass del bloqueo de capturas;
- ver de nuevo o conservar mensajes "ver una vez";
- guardar mensajes efímeros o los que el otro eliminó;
- ver historias de forma anónima.

---

## 2. Arquitectura objetivo

```
app/src/main/java/com/maciasdxv/igglass/
├── core/
│   ├── Feature.kt          # interfaz: id, nombre, ajustes, install()
│   ├── FeatureRegistry.kt  # lista de features, aislamiento de fallos
│   ├── Resolver.kt         # DexKit: resuelve clases/métodos por firma
│   └── ResolverCache.kt    # caché por versionCode de Instagram
├── config/
│   └── ConfigStore.kt      # ajustes compartidos app <-> hooks (secciones)
├── features/
│   ├── glassbar/           # lo actual (TabBarGlass, OffThreadPill, ...)
│   ├── download/
│   ├── cleanup/
│   ├── navigation/
│   └── focus/
├── download/
│   └── DownloadService.kt  # guarda desde la app del módulo, vía MediaStore
└── app/                    # UI de ajustes (Compose + miuix)
```

### Principios
1. **Feature = unidad aislada.** Si `install()` lanza excepción, esa feature se marca como "falló" y el resto sigue.
2. **Nada de nombres ofuscados a mano.** Todo se busca con DexKit por firma (strings, tipos, estructura) y se cachea por versión de IG. Si no se encuentra, la feature queda "no disponible en esta versión", no crashea.
3. **La app del módulo hace el trabajo pesado.** Instagram solo captura la URL o el stream; guardar y nombrar el archivo lo hace nuestro servicio. Así no pedimos permisos de almacenamiento a IG.
4. **Estado visible.** Cada feature reporta: `OK` / `no encontrada` / `error`. Se muestra en la pestaña de estado de la app.
5. **La barra no se toca** en la Fase 0 salvo para moverla de carpeta y registrarla como feature.

---

## 3. Fases

### Fase 0: Esqueleto (sin cambios visibles)
- [ ] Crear `Feature`, `FeatureRegistry`, `ConfigStore`.
- [ ] Mover la barra a `features/glassbar/` registrada como feature.
- [ ] Añadir DexKit y `Resolver` + caché (sin features que lo usen aún).
- [ ] Pantalla de estado por feature.
- **Criterio de salida:** la barra se ve y se comporta igual que en v1.0.4.

### Fase 1: Descargas
- [ ] Resolver: localizar el punto donde Instagram obtiene la URL del media (post/reel/historia).
- [ ] Menú o botón de descarga integrado a la UI de IG.
- [ ] `DownloadService`: descarga, nombre `usuario_fecha`, MediaStore.
- [ ] Ajustes: carpeta por usuario, timestamp, ruta.
- **Criterio de salida:** descargar un reel y una historia propios y verlos en galería, en la versión de IG de prueba.

### Fase 2: Limpieza
- [ ] Anuncios y analytics.
- [ ] Sugerencias en feed, DMs, perfil.
- [ ] Limpiar parámetros de rastreo al compartir.

### Fase 3: Navegación y modo sin distracciones
- [ ] Ocultar o reordenar tabs, tab inicial (coordinar con la barra de cristal: la cápsula debe adaptarse al número de tabs).
- [ ] Modo sin distracciones.

### Fase 4: Extras
Una feature por PR, en el orden que quieras.

---

## 4. Flujo de trabajo por feature

1. **Ubicar.** Con la APK de Instagram en `jadx` (o el dump de vistas de `ViewDumper`), localizar la clase/método. Anotar strings únicos que sirvan de firma.
2. **Referencia (solo mapa).** Mirar en Purrfect qué clase engancha para esa función. No copiar código si se eligió la opción C.
3. **Resolver.** Escribir la firma DexKit en `Resolver`. Probar que resuelve en la versión actual de IG.
4. **Hook.** Implementar `install()` con `try/catch`; registrar el resultado en el estado.
5. **Ajustes.** Añadir las opciones en `ConfigStore` y en la UI.
6. **Probar en el dispositivo** (ver sección 5).
7. **Un commit por feature**, mensaje claro. Actualizar CHANGELOG solo al preparar release.

---

## 5. Entorno local

### Requisitos
- JDK 17+, Android SDK (compileSdk según `app/build.gradle.kts`), `adb`.
- Dispositivo con **LSPosed/Vector** y Instagram instalado, módulo activado solo para `com.instagram.android`.
- `jadx-gui` para leer la APK de Instagram.

### Comandos
```bash
# compilar
./gradlew assembleDebug --no-daemon -q

# instalar
adb install -r app/build/outputs/apk/debug/*.apk

# reiniciar Instagram tras instalar
adb shell am force-stop com.instagram.android

# logs del módulo
adb logcat -s LSPosed Vector IGGlass:V

# volcar la jerarquía de vistas (ya existe ViewDumper)
```

### Referencia de Purrfect (solo lectura)
```bash
git clone --depth 1 https://www.purrfectgit.com/git/particle-box/purrfect.git ../purrfect-ref
```
Archivos útiles como mapa:
- `core/src/main/kotlin/me/eternal/purrfect/core/instagram/InstagramHooks.kt` (enorme, buscar por feature)
- `core/.../instagram/InstagramDexKitBridge.kt` (cómo resuelven clases)
- `common/.../config/impl/InstagramConfig.kt` (lista completa de opciones)
- `app/.../instagram/InstagramDownloadSaveService.kt` (guardado de descargas)

---

## 6. Pruebas y release

- **Prueba mínima por feature:** activar, reiniciar IG, usarla, desactivar, reiniciar, confirmar que IG vuelve a lo normal.
- **Regresión de la barra:** abrir IG en frío, cambiar de tab y scrollear en los primeros segundos (es donde aparecen los saltos conocidos).
- **Versiones:** anotar con qué `versionCode` de IG se probó cada feature. Si IG actualiza, la feature puede quedar "no encontrada" hasta ajustar la firma.
- **Release:** workflow `release.yml` con `version`. Las notas salen de la sección `## <version>` del CHANGELOG.

---

## 7. Reglas del proyecto

- Una feature por rama (`feat/download`, `feat/cleanup`, ...), PR a `v2` o a `main` según lo decidido.
- Ninguna feature de la lista "No entra".
- Nada de copiar código de Purrfect hasta cerrar la decisión de licencia.
- Si una feature depende de una clase ofuscada, siempre con DexKit + caché, nunca con nombre fijo.
- Mantener `NOTICE` actualizado con créditos (SnapEnhance/Purrfect si se usa algo, DexKit, miuix, etc.).

---

## 8. Siguiente paso

Responder las dos decisiones de la sección 0. Con eso se arranca la **Fase 0**.
