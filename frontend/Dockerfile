FROM node:22-alpine AS build
WORKDIR /build
COPY package*.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
ENV VITE_API_BASE_URL=https://localhost:8443/api/v1
RUN npm run build

FROM nginx:stable-alpine
COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=build /build/dist /srv/placeflow
USER nginx
ENTRYPOINT ["nginx","-g","daemon off;"]
