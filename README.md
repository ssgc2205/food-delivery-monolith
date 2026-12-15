# Food Delivery Backend — Monolith

A small Spring Boot backend for a food delivery app. **One app, one database, one deployable JAR.**

Customers browse restaurants and place orders. Restaurant owners create restaurants, add menu items, and move orders through `PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED`.

**Stack:** Java 21 · Spring Boot 3.4 · Spring Web · Spring Data JPA (Hibernate) · Spring Security + JWT · H2 in-memory database · Lombok · Docker

---

## 1. Run it

```bash
mvn spring-boot:run        # starts on http://localhost:8080
mvn test                   # runs the end-to-end test of the whole order flow
```

Nothing else to install: H2 runs inside the app, and the data resets on every restart.

### Or run it with Docker (no Java or Maven needed on your machine)

```bash
docker compose up --build    # builds the image and starts on http://localhost:8080
docker compose down          # stops it
```

| File | What it does |
|---|---|
| `Dockerfile` | Two stages. Stage 1 uses a Maven + JDK image to build the JAR. Stage 2 copies only the JAR into a small Java-runtime image and runs it as a non-root user. |
| `docker-compose.yml` | One service. Maps port 8080 and passes the JWT secret as an environment variable. |
| `.dockerignore` | Keeps `target/`, IDE files and docs out of the build context, so builds are faster. |

On startup, demo data is created for you (both passwords are `password123`):

| Who | Email | Role |
|---|---|---|
| Ravi | owner@demo.com | RESTAURANT_OWNER (owns "Chennai Dosa Corner", restaurant id 1) |
| Surya | customer@demo.com | CUSTOMER |

Open `requests.http` in IntelliJ or VS Code (REST Client extension) and click through the requests in order.

---

## 2. The big picture

Think of it like a restaurant kitchen:

- **Controller** = the waiter. It takes the order (HTTP request), checks it's filled in properly, and hands it to the kitchen. It doesn't cook.
- **Service** = the chef. All the rules live here ("you can't cancel after the restaurant accepted", "this dish isn't from this restaurant").
- **Repository** = the pantry. It only fetches and stores things in the database.
- **JwtAuthFilter** = the security guard at the door. It checks your wristband (JWT) before you get in.

```
 HTTP request
     │
     ▼
┌──────────────────┐   no/bad token on a protected URL → 401
│  JwtAuthFilter   │   valid token → "this is Surya, role CUSTOMER"
└────────┬─────────┘
         ▼
┌──────────────────┐   @PreAuthorize("hasRole(...)") → wrong role → 403
│   Controller     │   @Valid on the body             → bad input  → 400
└────────┬─────────┘
         ▼
┌──────────────────┐   business rules, @Transactional
│    Service       │   throws NotFound / BadRequest / AccessDenied
└────────┬─────────┘
         ▼
┌──────────────────┐
│   Repository     │   Spring Data JPA writes the SQL
└────────┬─────────┘
         ▼
     H2 database  (one DB shared by all modules = monolith)

GlobalExceptionHandler turns any thrown exception into clean JSON: {"status": 404, "message": "..."}
```

---

## 3. Where everything is

```
com.surya.fooddelivery
├── FoodDeliveryApplication.java     entry point
│
├── auth/                            register + login
│   ├── AuthController               POST /api/auth/register, /login
│   ├── AuthService                  hashes passwords, checks them, issues JWT
│   └── AuthDtos                     request/response records
│
├── user/                            who you are
│   ├── User                         entity: name, email, password hash, role
│   ├── Role                         CUSTOMER | RESTAURANT_OWNER
│   └── UserRepository
│
├── restaurant/                      restaurants and their menus
│   ├── Restaurant, MenuItem         entities
│   ├── RestaurantController         list, create, view menu, add menu item
│   ├── RestaurantService            includes the "do you own this restaurant?" check
│   ├── RestaurantDtos
│   └── RestaurantRepository, MenuItemRepository
│
├── order/                           the core of the app
│   ├── Order, OrderItem             entities
│   ├── OrderStatus                  the status flow (state machine)
│   ├── OrderController              place, my orders, cancel, restaurant orders, update status
│   ├── OrderService                 all order rules
│   ├── OrderDtos
│   └── OrderRepository
│
├── security/
│   ├── SecurityConfig               which URLs are public, stateless sessions, adds the JWT filter
│   ├── JwtAuthFilter                reads "Authorization: Bearer <token>" on every request
│   └── JwtService                   creates and verifies tokens
│
└── common/
    ├── GlobalExceptionHandler       exception → HTTP status + JSON
    ├── NotFoundException (404), BadRequestException (400)
    └── DemoDataSeeder               creates demo users/restaurant on startup
```

The code is **packaged by feature** (auth, restaurant, order), not by layer (all controllers in one folder). Each feature folder has its own controller → service → repository.

---

## 4. Data model (5 tables)

```
users ──< restaurant ──< menu_item
  │           │              │
  │           │              │
  └────< orders >────────────┘ (via order_item)
            │
            └──< order_item >── menu_item

users        (id, name, email UNIQUE, password, role)
restaurant   (id, name, address, owner_id → users)
menu_item    (id, name, price, available, restaurant_id → restaurant)
orders       (id, customer_id → users, restaurant_id → restaurant, total_amount, status, created_at)
order_item   (id, order_id → orders, menu_item_id → menu_item, item_name, unit_price, quantity)
```

`──<` means one-to-many. One owner has many restaurants; one order has many order items.

---

## 5. API

| Method | URL | Who | What |
|---|---|---|---|
| POST | `/api/auth/register` | anyone | create account, returns JWT |
| POST | `/api/auth/login` | anyone | returns JWT |
| GET | `/api/restaurants` | anyone | list restaurants |
| GET | `/api/restaurants/{id}/menu` | anyone | view a menu |
| POST | `/api/restaurants` | OWNER | create a restaurant |
| POST | `/api/restaurants/{id}/menu` | OWNER (of that restaurant) | add a menu item |
| POST | `/api/orders` | CUSTOMER | place an order |
| GET | `/api/orders/my` | CUSTOMER | my order history |
| POST | `/api/orders/{id}/cancel` | CUSTOMER (own order) | cancel, only while PLACED |
| GET | `/api/orders/restaurant/{restaurantId}` | OWNER (of that restaurant) | incoming orders |
| PATCH | `/api/orders/{id}/status` | OWNER (of that restaurant) | move order to next status |

Protected endpoints need the header `Authorization: Bearer <token>`.

---

## 6. Life of one request: "place an order"

```
POST /api/orders
Authorization: Bearer eyJhbGc...
{"restaurantId": 1, "items": [{"menuItemId": 1, "quantity": 2}]}
```

1. **JwtAuthFilter** verifies the token's signature, reads the email inside it, loads the User, and marks the request as "logged in as CUSTOMER".
2. **OrderController.placeOrder**: `@PreAuthorize("hasRole('CUSTOMER')")` passes. `@Valid` checks the items list isn't empty and every quantity is ≥ 1.
3. **OrderService.placeOrder** (inside one `@Transactional`):
   - loads the restaurant (404 if missing)
   - for each item: loads the menu item, checks it belongs to **this** restaurant and is available
   - copies the item's current name and price into an `OrderItem` (price snapshot)
   - adds up the total **on the server** (the client never sends prices)
   - saves the Order; its items are saved automatically (`cascade = ALL`)
4. Returns `201 Created` with an `OrderResponse` DTO.

If anything fails halfway, the transaction rolls back and nothing is saved.

---

## 7. Order status flow

```
PLACED ──► ACCEPTED ──► PREPARING ──► OUT_FOR_DELIVERY ──► DELIVERED
   │           │
   └───────────┴──► CANCELLED
```

The rules live in one method: `OrderStatus.canMoveTo(next)`. Any illegal jump (e.g. PLACED → DELIVERED) returns 400.
- The owner drives the order forward.
- The customer can cancel **only while PLACED**. Once the kitchen has accepted it, it's too late.

---

## 8. Design decisions (and why)

| Decision | Why |
|---|---|
| **Monolith** | Small team, simple domain. One deploy, one DB, and calls between modules are plain method calls: no network failures, no distributed transactions. |
| **Package by feature** | Each folder is a future microservice boundary. `order` only talks to `restaurant` through `RestaurantService`, so it's easy to split later. |
| **Stateless JWT** | No server-side session, so you can run 3 copies of the app behind a load balancer and any copy can serve any request. |
| **Role check + ownership check** | `hasRole('RESTAURANT_OWNER')` says *you are an owner*; `getOwnedRestaurant()` says *you own **this** restaurant*. Without the second check, any owner could edit any restaurant. |
| **BigDecimal for money** | `double` can't represent 0.1 exactly. Money must be exact. |
| **Price snapshot in OrderItem** | If the price changes tomorrow, old orders must still show what was paid. |
| **Prices computed on the server** | Never trust the client with prices, or someone could send `"price": 1`. |
| **DTOs, not entities, in responses** | Don't leak password hashes; avoid lazy-loading errors; the API stays stable if the DB changes. |
| **`@Transactional` on service methods** | Placing an order is all-or-nothing. |
| **`FetchType.LAZY`** | Don't load the owner/restaurant unless the code actually uses it. |
| **`open-in-view: false`** | All DB access happens inside the service layer, not while JSON is being written. |
| **GlobalExceptionHandler** | Services just `throw`; one class maps exceptions to HTTP codes. |
| **BCrypt for passwords** | Slow and salted on purpose, so leaked hashes are hard to crack. |

---

## 9. Likely interview questions

**Why a monolith and not microservices?**
For an app this size, a monolith is faster to build, test, and deploy, and easier to debug: one log, one stack trace. Microservices pay off when separate teams need to deploy independently or parts need to scale differently. I kept feature packages separate so it can be split later.

**How would you split it into microservices?**
Each package becomes a service: auth, restaurant, order. Then:
- method calls become HTTP calls (Feign) or events (Kafka)
- each service gets its own database
- `@Transactional` across modules no longer works, so you need a saga (e.g. order → payment → if payment fails, cancel order)
- an API gateway sits in front.

**How does JWT auth work here?**
On login the server signs a token holding the email and role, using a secret key. The client sends it on every request. `JwtAuthFilter` checks the signature: if someone edits the token, the signature breaks. There's no session lookup, so it's stateless.
Downside: you can't easily revoke a token before it expires. Fixes: short expiry plus refresh tokens, or a denylist.

**How do you stop one owner editing another owner's restaurant?**
The role check isn't enough. `RestaurantService.getOwnedRestaurant()` compares the restaurant's `owner_id` with the logged-in user's id, and throws `AccessDeniedException` (403) if they differ.

**What if two requests update the same order at the same time?**
Right now, last write wins. The fix is optimistic locking: add `@Version private Long version;` to `Order`. Hibernate then adds `WHERE version = ?` to the update, and the second writer gets an `OptimisticLockException` (return 409 Conflict).

**Is there an N+1 query problem?**
Yes. `getMyOrders` loads N orders, then lazily loads each order's items and restaurant, which is 1 + N queries. The fix is `@EntityGraph(attributePaths = {"items", "restaurant"})` or a `JOIN FETCH` query on the repository method. Add pagination (`Pageable`) too.

**How would you scale it?**
1. Run several instances behind a load balancer (possible because it's stateless).
2. Move to PostgreSQL and add indexes on `orders.customer_id`, `orders.restaurant_id`, `menu_item.restaurant_id`.
3. Cache restaurant lists and menus (Redis), since they're read far more than written.
4. Add read replicas for the database.
5. Only then consider splitting out the hottest part (usually orders).

**Where would payment go?**
In `placeOrder`, before saving: call a payment gateway (Razorpay/Stripe). Better: save the order as `PAYMENT_PENDING`, redirect to the gateway, and confirm via a webhook. Webhooks must be idempotent because gateways retry them.

**How would you add real-time order tracking?**
WebSockets (Spring STOMP): when `updateStatus` changes the status, publish to `/topic/orders/{id}` and the customer's app updates live. Simpler alternative: the client polls `GET /api/orders/my` every few seconds.

**Walk me through your Dockerfile.**
It's a multi-stage build. Stage 1 (`maven:3.9-eclipse-temurin-21`) copies `pom.xml` first and downloads dependencies, then copies `src` and builds the JAR. Copying `pom.xml` separately means Docker caches the dependency layer: changing code doesn't re-download everything. Stage 2 (`eclipse-temurin:21-jre`) copies only the JAR, so the final image has no Maven, no JDK and no source code. It's smaller and has less attack surface. It also runs as a non-root user.

**How do you handle secrets in Docker?**
The JWT secret is passed in as an environment variable (`APP_JWT_SECRET`). Spring maps it to `app.jwt.secret`, so it's not baked into the image. In production it would come from a secrets manager (AWS Secrets Manager, Kubernetes Secrets), not from `docker-compose.yml`.

**If you added PostgreSQL, what changes?**
Add a `postgres` service to `docker-compose.yml` with a volume so data survives restarts. Swap the H2 dependency for the PostgreSQL driver. Point `SPRING_DATASOURCE_URL` at `jdbc:postgresql://postgres:5432/fooddb`: containers reach each other by service name, not `localhost`.

**Why `@Transactional(readOnly = true)` on reads?**
It tells Hibernate it can skip dirty-checking (slightly faster), and it documents intent.

**Why doesn't `updateStatus` call `save()`?**
The order was loaded inside a transaction, so it's a *managed* entity. Hibernate notices the change and writes it on commit (dirty checking).

---

## 10. What's deliberately left out (good "next steps" to mention)

- Real database (PostgreSQL) + migrations (Flyway)
- Payments, delivery partners, ratings
- Pagination on list endpoints
- Optimistic locking (`@Version`) on Order
- Refresh tokens
- Swagger/OpenAPI docs (`springdoc-openapi`)
- Health checks (Spring Boot Actuator) for the container
