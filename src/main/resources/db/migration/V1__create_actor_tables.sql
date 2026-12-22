-- ============================================
-- Migration V1: Actor and Authentication Tables
-- ============================================

-- 1. Users table

CREATE TABLE users (
                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                       name VARCHAR(100) NOT NULL,

                       email VARCHAR(255) NOT NULL,

                       password_hash VARCHAR(255) NOT NULL,

                       role VARCHAR(20) NOT NULL,

                       created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       CONSTRAINT chk_users_name
                           CHECK (length(trim(name)) > 0),

                       CONSTRAINT chk_users_email
                           CHECK (
                               length(trim(email)) > 0
                                   AND email = lower(trim(email))
                               ),

                       CONSTRAINT uq_users_email
                           UNIQUE (email),

                       CONSTRAINT chk_users_role
                           CHECK (
                               role IN (
                                        'CUSTOMER',
                                        'RESTAURANT',
                                        'RIDER',
                                        'ADMIN'
                                   )
                               )
);


-- 2. Restaurants table

CREATE TABLE restaurants (
                             id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                             user_id UUID NOT NULL,

                             name VARCHAR(150) NOT NULL,

                             latitude DOUBLE PRECISION NOT NULL,

                             longitude DOUBLE PRECISION NOT NULL,

                             created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                             updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                             CONSTRAINT uq_restaurants_user
                                 UNIQUE (user_id),

                             CONSTRAINT fk_restaurants_user
                                 FOREIGN KEY (user_id)
                                     REFERENCES users(id),

                             CONSTRAINT chk_restaurants_name
                                 CHECK (length(trim(name)) > 0),

                             CONSTRAINT chk_restaurants_latitude
                                 CHECK (latitude BETWEEN -90 AND 90),

                             CONSTRAINT chk_restaurants_longitude
                                 CHECK (longitude BETWEEN -180 AND 180)
);


-- 3. Riders table

CREATE TABLE riders (
                        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                        user_id UUID NOT NULL,

                        capacity INTEGER NOT NULL DEFAULT 2,

                        active_load INTEGER NOT NULL DEFAULT 0,

                        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                        updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                        CONSTRAINT uq_riders_user
                            UNIQUE (user_id),

                        CONSTRAINT fk_riders_user
                            FOREIGN KEY (user_id)
                                REFERENCES users(id),

                        CONSTRAINT chk_riders_capacity
                            CHECK (capacity > 0),

                        CONSTRAINT chk_riders_active_load
                            CHECK (
                                active_load >= 0
                                    AND active_load <= capacity
                                )
);


-- 4. Indexes

CREATE INDEX idx_users_role
    ON users(role);