package com.example.farmmate.domain

enum class Period { MORNING, EVENING }
enum class DeliverySchedule { MORNING, EVENING, BOTH }
enum class BillingCycle { DAILY, WEEKLY, MONTHLY }
enum class CustomerStatus { ACTIVE, INACTIVE }
enum class PaymentMethod { CASH, BANK_TRANSFER, DIGITAL_WALLET, OTHER }
enum class SyncStatus { PENDING, SYNCED, FAILED }
enum class SyncOperation { UPSERT, DELETE }
