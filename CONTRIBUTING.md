# Contribuir a NEXUS Ecosystem

¡Gracias por ayudar a construir el ecosistema **NEXUS** y el futuro **NEXUS OS**!

## Flujo de trabajo

1. Haz un fork del repositorio y crea una rama desde `main`:
   ```bash
   git checkout -b feat/mi-mejora
   ```
2. Respeta la estructura modular (`app/`, `desktop/`, `browser/`, `search-backend/`, `ai-core/`, `shared-api/`, `website/`).
3. Antes de abrir un Pull Request, verifica:
   - Sin claves privadas, keystores ni API keys en el código.
   - Sin permisos amplios innecesarios en Android.
   - Todas las pruebas pasan localmente:
     ```bash
     ./gradlew test :app:testDebugUnitTest
     node --test ai-core/tests/ai-core.test.js desktop/tests/desktop.test.js browser/tests/browser.test.js
     python3 -m unittest discover -s search-backend/tests -t search-backend -v
     (cd website && npm test)
     ```
4. Los workflows independientes de GitHub Actions (`android-build.yml`, `desktop-build.yml`, `website-deploy.yml`, `quality.yml`) validarán cada módulo de forma aislada.
