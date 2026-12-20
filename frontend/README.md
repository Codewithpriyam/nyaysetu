# NyayaSetu frontend

The React single-page application includes legal guides, district search, the legal assistant and separate client, advocate and administrator workspaces. See the [project README](../README.md) for the [architecture](../README.md#system-architecture), [directory data limitations](../README.md#features-and-roles) and [local setup](../README.md#local-setup).

## Development

Use Node.js `^20.19.0` or `>=22.12.0`. From `frontend/`, copy [.env.example](.env.example) to `.env` if you do not already have one. Set `VITE_CLERK_PUBLISHABLE_KEY` and `VITE_API_BASE_URL`. The local API base is `http://localhost:8080/api/v1`. Use an explicit HTTPS API base for a deployed build.

Run `npm ci` and `npm run dev`. Start the Spring Boot API separately. Clerk supplies the session token, and the [API client](src/services/api.js) sends it with authenticated requests. Provider secrets belong in the backend environment.

| Command | Purpose |
| --- | --- |
| `npm run dev` | Start Vite |
| `npm run lint` | Run Oxlint |
| `npm run build` | Build the frontend into `dist/` |
| `npm run preview` | Preview the built assets locally |
