<?php
/* Plugin Name: Video Plugins App
 * Description: اتصال اپلیکیشن Video Plugins و آمار آن
 * Version: 2.0 */
if (!defined('ABSPATH')) exit;
if (function_exists('vps_item')) {
    add_action('admin_notices', function () { echo '<div class="notice notice-error"><p>Video Plugins App: افزونه قدیمی VP Store API را غیرفعال و حذف کنید.</p></div>'; });
    return;
}
require __DIR__ . '/core.php';
require __DIR__ . '/stats.php';
require __DIR__ . '/shop.php';
