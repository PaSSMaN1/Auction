# Аукцион — Android-приложение (Kotlin)

Учебный MVP аукциона: выкладка лотов, ставки, завершение аукциона, выигрыши, корзина и фиктивное оформление заказа.
Роли: гость (просмотр), пользователь (лоты/ставки/корзина), админ (удаление лотов).

## Запуск
1. Открыть проект в Android Studio, дождаться Sync.
2. Запустить на эмуляторе/устройстве.
3. Демо-аккаунты: Два пользователя: `1 / 123456`, `2 / 123456`; Администратор: `3 / 123456`.

## Стек технологий
Kotlin · MVVM · Room · LiveData/ViewModel · WorkManager · Material 3 · JUnit + AndroidX Test.

## Структура проекта
```
com.example.auction
├── Data.kt            — сущности, DAO, база Room
├── Logic.kt           — хэш, валидация, правила, фильтры, форматирование
├── Repo.kt            — репозиторий и внешний API
├── App.kt             — сессия, настройки, DI, стартовые данные
├── Tools.kt           — фото, уведомления, CSV, гостевой доступ
├── AuthActivity.kt    — вход, регистрация, сброс пароля, гость
├── MainActivity.kt    — список, вкладки, поиск, сортировка, корзина
├── DetailActivity.kt  — карточка лота, ставки, завершение, корзина
├── EditActivity.kt    — создание/редактирование лота, фото
└── ProfileActivity.kt — профиль, тема, уведомления, экспорт, выход
```

## Архитектура
UI (Activity) → ViewModel → Repo → Room / Retrofit → LiveData → UI

## Схема БД
```mermaid
erDiagram
    users ||--o{ lots : "продаёт"
    lots ||--o{ bids : "имеет"
    users {
        long id
        string login
        string email
        string passHash
        string role
    }
    lots {
        long id
        string title
        string description
        double startPrice
        double price
        long endTime
        long sellerId
        string sellerLogin
        long winnerId
        string winnerLogin
        string image
        bool inCart
        bool sold
    }
    bids {
        long id
        long lotId
        long userId
        string userLogin
        double amount
        long time
    }
```

## Тесты
- Юнит: `app/src/test` → Run (валидация, правила, поиск/сортировка).
- Интеграционные: `app/src/androidTest` → Run на эмуляторе (Room, цикл аукциона, права админа).

## Ручной чек-лист
1. Регистрация с ошибками (пустой логин, короткий пароль, несовпадение паролей).
2. Вход `1 / 123456`, неверный пароль → отказ.
3. «Забыли пароль»: логин `1`, email `1@auction.ru`, новый пароль → вход с новым паролем.
4. Гость: просмотр списка, попытка ставки/корзины → предложение войти.
5. Пользователь `1`: создать лот (1 минута), редактировать цену без ставок.
6. Пользователь `2`: ставка на чужой лот, ставка ниже шага → отказ.
7. Продавец `1`: «Завершить аукцион».
8. Пользователь `2`: «Выигрыши» → «В корзину» → «Корзина» → «Оформить заказ» → сообщение.
9. Админ `3`: удалить любой лот.
10. Поворот экрана, тёмная тема, экспорт CSV.
