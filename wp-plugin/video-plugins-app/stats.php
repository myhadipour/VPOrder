<?php
if (!defined('ABSPATH')) exit;
function vps_table() { global $wpdb; return $wpdb->prefix . 'vps_stats'; }

add_action('init', function () {
    if (get_option('vps_db') === '1') return;
    require_once ABSPATH . 'wp-admin/includes/upgrade.php';
    global $wpdb;
    dbDelta("CREATE TABLE " . vps_table() . " (
  device varchar(36) NOT NULL,
  type varchar(10) NOT NULL,
  ref bigint(20) NOT NULL DEFAULT 0,
  info varchar(40) NOT NULL DEFAULT '',
  created int(11) NOT NULL,
  seen int(11) NOT NULL,
  PRIMARY KEY  (device,type,ref),
  KEY type_seen (type,seen)
) " . $wpdb->get_charset_collate() . ";");
    update_option('vps_db', '1');
});

add_action('rest_api_init', function () {
    register_rest_route('vpapp/v1', '/track', array('methods' => 'POST', 'permission_callback' => '__return_true', 'callback' => function ($r) {
        global $wpdb;
        $device = (string) $r['device']; $type = (string) $r['type'];
        if (!preg_match('/^[a-f0-9\-]{36}$/', $device) || !in_array($type, array('install', 'received', 'opened', 'view', 'buy'), true)) return array('ok' => false);
        $key = 'vps_rl_' . md5(isset($_SERVER['REMOTE_ADDR']) ? $_SERVER['REMOTE_ADDR'] : '');
        $n = (int) get_transient($key);
        if ($n > 600) return array('ok' => false);
        set_transient($key, $n + 1, HOUR_IN_SECONDS);
        $now = time();
        $wpdb->query($wpdb->prepare("INSERT INTO " . vps_table() . " (device,type,ref,info,created,seen) VALUES (%s,%s,%d,%s,%d,%d) ON DUPLICATE KEY UPDATE seen=%d, info=%s",
            $device, $type, absint($r['ref']), substr(sanitize_text_field($r['info']), 0, 40), $now, $now, $now, substr(sanitize_text_field($r['info']), 0, 40)));
        return array('ok' => true);
    }));
});

add_action('admin_menu', function () { add_menu_page('آمار اپلیکیشن', 'آمار اپلیکیشن', 'manage_options', 'vps-stats', 'vps_stats_page', 'dashicons-chart-bar', 58); });

function vps_stats_page() {
    global $wpdb; $t = vps_table(); $now = time();
    $count = function ($type, $col = 'seen', $days = 0) use ($wpdb, $t, $now) {
        return (int) $wpdb->get_var($wpdb->prepare("SELECT COUNT(*) FROM $t WHERE type=%s AND $col>=%d", $type, $days ? $now - $days * DAY_IN_SECONDS : 0));
    };
    $table = function ($title, $head, $rows) {
        echo '<h2>' . esc_html($title) . '</h2><table class="widefat striped" style="max-width:900px"><thead><tr>';
        foreach ($head as $h) echo '<th>' . esc_html($h) . '</th>';
        echo '</tr></thead><tbody>';
        foreach ($rows as $row) { echo '<tr>'; foreach ($row as $c) echo '<td>' . esc_html($c) . '</td>'; echo '</tr>'; }
        if (!$rows) echo '<tr><td colspan="' . count($head) . '">هنوز داده‌ای نیست</td></tr>';
        echo '</tbody></table>';
    };
    echo '<div class="wrap" dir="rtl"><h1>آمار اپلیکیشن</h1>';
    $table('کاربران', array('کل نصب‌ها', 'فعال امروز', 'فعال ۷ روز', 'فعال ۳۰ روز', 'نصب جدید ۷ روز'),
        array(array($count('install'), $count('install', 'seen', 1), $count('install', 'seen', 7), $count('install', 'seen', 30), $count('install', 'created', 7))));

    $rows = array();
    foreach (array_reverse(get_option('vps_events', array())) as $e) {
        $ref = (int) ($e['id'] / 1000);
        $got = (int) $wpdb->get_var($wpdb->prepare("SELECT COUNT(*) FROM $t WHERE type='received' AND ref=%d", $ref));
        $open = (int) $wpdb->get_var($wpdb->prepare("SELECT COUNT(*) FROM $t WHERE type='opened' AND ref=%d", $ref));
        $rows[] = array($e['title'], $e['type'] === '2' ? 'آپدیت' : 'جدید', wp_date('Y/m/d H:i', $e['time']), $got, $open, $got ? round($open * 100 / $got) . '%' : '-');
    }
    $table('اعلان‌ها (۳۰ مورد آخر)', array('محصول', 'نوع', 'زمان', 'دریافت', 'باز شده', 'نرخ باز کردن'), $rows);

    foreach (array('view' => 'محصولات پربازدید در اپ', 'buy' => 'بیشترین کلیک «خرید و دانلود»') as $type => $title) {
        $rows = array();
        foreach ($wpdb->get_results($wpdb->prepare("SELECT ref, COUNT(*) c FROM $t WHERE type=%s GROUP BY ref ORDER BY c DESC LIMIT 15", $type)) as $x) $rows[] = array(get_the_title($x->ref), $x->c);
        $table($title, array('محصول', 'تعداد کاربر'), $rows);
    }
    $rows = array();
    foreach ($wpdb->get_results("SELECT info, COUNT(*) c FROM $t WHERE type='install' GROUP BY info ORDER BY c DESC LIMIT 15") as $x) $rows[] = array($x->info, $x->c);
    $table('نسخه اپ و اندروید', array('نسخه', 'تعداد'), $rows);
    echo '<p>عددها تقریبی‌اند: حذف برنامه قابل تشخیص نیست و نصب مجدد یک کاربر جدید حساب می‌شود.</p></div>';
}
