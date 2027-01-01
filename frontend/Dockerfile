# Étape 1 : construction (dépendances de développement comprises : TypeScript, ESLint)
FROM node:26-alpine AS construction
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Étape 2 : image finale, sortie « standalone » seulement, sans outil de construction et sans compte root
FROM node:26-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 HOSTNAME=0.0.0.0 PORT=3000
RUN addgroup -S vigiesoc && adduser -S -G vigiesoc vigiesoc
COPY --from=construction --chown=vigiesoc:vigiesoc /app/.next/standalone ./
COPY --from=construction --chown=vigiesoc:vigiesoc /app/.next/static ./.next/static
COPY --from=construction --chown=vigiesoc:vigiesoc /app/public ./public
USER vigiesoc
EXPOSE 3000
CMD ["node", "server.js"]
