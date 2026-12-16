<?php
namespace App;

function format_price(float $amount, string $currency = 'EUR'): string
{
    if ($amount < 0) {
        return '-' . $currency;
    }
    return $currency . $amount;
}
