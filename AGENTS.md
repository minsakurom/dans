# Instrucciones para agentes

- Después de completar cualquier cambio en este repositorio, crea un commit con un mensaje descriptivo y súbelo a `origin` en la rama actual.
- No dejes cambios sin confirmar ni commits sin publicar al terminar una tarea.
- El hook `post-commit` ya hace `git push` automáticamente; aun así, verifica que el push haya funcionado. Si falla, avisa al usuario.
- Nunca subas secretos, tokens, keystores ni archivos `.env` (ya están en `.gitignore`).
