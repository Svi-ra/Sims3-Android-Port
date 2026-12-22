# Nokia 2700 Classic — Interactive UI Bundle (v3, 240×320 Screen)

Вся геометрия пересчитана по замерам оригинального фото под **нативное разрешение пустого экрана `240×320 px`** (QVGA portrait, холст `400×900 px`). Хромированная рамка выполнена единым литым контуром без разделительных линий.

## Содержимое архива

- `manifest.json` — координаты корпуса (`372×864`), пустого экрана (`x: 80, y: 167, 240×320 px`), всех 19 кнопок и декоративных элементов (в `px` и нормализованных долях `0..1`).
- `index.html`, `styles.css`, `app.js` — автономный пример с переключением масштаба `1:1 (240×320)` и контроллером `NokiaPhoneUI`.
- `assets/phone_body_empty_screen.svg` — корпус с прозрачным вырезом под экран `240×320 px`.
- `assets/phone_screen_mask.svg` — точная маска экрана `240×320 px`.
- `assets/phone_complete_reference.svg` — полный референсный SVG с пустым экраном.
- `assets/btn_*.svg` — отдельные SVG-ресурсы кнопок.

## Подключение экрана 240×320 px

```js
document.querySelector('#phone-screen-slot').appendChild(yourCanvasOrApp);
```
