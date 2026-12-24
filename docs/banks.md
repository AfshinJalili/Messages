# Banks

The 43 banks and credit institutions the app can name, in `helpers/Bank.kt`: name, logo, how the bank writes its name, and the numbers it texts from. Banks that have merged into another (Ayandeh, Noor and Caspian into Melli; Ansar, Ghavamin, Hekmat, Kosar and Mehr Eghtesad into Sepah) stay, because their old SMS still carry their own name.

## Sender numbers

There is no official public list of which number belongs to which bank; the Central Bank publishes none that we found. The numbers in `Bank.kt` come from, in this order:

1. SMS received on real phones, ours and those behind [bank-sms-ir](https://github.com/Abolfazlrwm/bank-sms-ir) (MIT).
2. Published lists of banks' SMS numbers, such as [raygansms.com](https://raygansms.com) and [melipayamak.com](https://www.melipayamak.com).

A number that two sources give to different banks is left out, unless one of them saw it on a phone. Write it without `+98`, `98` or `0`. `BankSmsTest` fails when two banks have the same number. A sender that is not listed is still recognised when the SMS names the bank, which most do.

## Which numbers are one account

`helpers/BankAccountLinks.kt`. A bank writes an account by its number in one SMS and by its card in the next, and never says that they belong together. The balances do: on one account each balance is the one before it plus what moved, whichever number the SMS wrote. A card and an account are joined when their balances follow each other, and kept apart when each follows only its own. When there are too few SMS to tell, a bank's cards go to its only account. Two different account numbers are never joined.

## Logos

`app/src/main/res/drawable-nodpi/bank_*.webp`, 144 px on a white tile so that they read in the dark theme. They are the banks' trademarks, shown only to say which bank an account is at. The drawings come from:

- [zegond/logos-per-banks](https://github.com/zegond/logos-per-banks), CC0 1.0: all but the ones below.
- [mehrnet/IranianBanks](https://github.com/mehrnet/IranianBanks), MIT, Copyright (c) 2026 MehrNet: blubank, Karafarin, Bankino, Wepod, Tobank, Omid Bank.
- hibank.ir: Hibank.

To add one: `rsvg-convert -w 120 -h 120 -a logo.svg -o logo.png`, then `magick logo.png -background white -gravity center -extent 144x144 -alpha remove -alpha off -strip -quality 90 bank_<name>.webp`.
