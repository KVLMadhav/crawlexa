FROM node:22-bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends chromium ca-certificates && rm -rf /var/lib/apt/lists/* && useradd --uid 10001 --create-home browser
WORKDIR /srv/lab
COPY package*.json ./
RUN npm ci --omit=dev
COPY server.mjs ./
USER browser
ENV CHROME_PATH=/usr/bin/chromium
CMD ["node", "server.mjs"]
