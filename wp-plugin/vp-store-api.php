<?php
/* Plugin Name: VP Store API
 * Description: API برای اپلیکیشن مشتریان ویدیو پلاگین
 * Version: 1.2 */
if (!defined('ABSPATH')) exit;
require_once __DIR__ . '/vps-stats.php';

function vps_item($p) {
    $price = '';
    $dl = get_posts(array('post_type' => 'download', 'name' => $p->post_name, 'posts_per_page' => 1, 'fields' => 'ids'));
    if ($dl && function_exists('edd_get_download_price')) $price = edd_get_download_price($dl[0]);
    return array('id' => $p->ID, 'title' => html_entity_decode(get_the_title($p), ENT_QUOTES, 'UTF-8'),
        'url' => get_permalink($p), 'image' => (string) get_the_post_thumbnail_url($p, 'large'),
        'badge' => (string) get_post_meta($p->ID, 'is_newpost', true), 'price' => (string) $price);
}
function vps_posts($args) {
    return array_map('vps_item', get_posts($args + array('post_type' => 'post', 'post_status' => 'publish', 'has_password' => false)));
}

add_action('rest_api_init', function () {
    $route = function ($path, $cb) { register_rest_route('vpapp/v1', $path, array('methods' => 'GET', 'callback' => $cb, 'permission_callback' => '__return_true')); };
    $route('/home', function () {
        $data = get_transient('vps_home2');
        if ($data) return $data;
        $cats = array('after-effects' => 'افتر افکت', 'davinci-resolve' => 'داوینچی', 'premiere-pro' => 'پریمیر پرو', 'photoshop' => 'فتوشاپ', 'cinema-4d' => 'سینما فوردی',
            'footage' => 'فوتیج', 'software' => 'نرم‌افزار', 'blender' => 'بلندر', 'illustrator' => 'ایلاستریتور', 'ai' => 'هوش مصنوعی');
        $rows = array(array('slug' => '', 'name' => 'جدیدترین مطالب', 'items' => vps_posts(array('numberposts' => 10))));
        foreach ($cats as $slug => $name)
            $rows[] = array('slug' => $slug, 'name' => $name, 'items' => vps_posts(array('numberposts' => 10, 'category_name' => $slug)));
        $history = function_exists('edd_get_option') ? (int) edd_get_option('purchase_history_page') : 0;
        $data = array('rows' => $rows, 'orders' => $history ? get_permalink($history) : home_url('/'));
        set_transient('vps_home2', $data, 5 * MINUTE_IN_SECONDS);
        return $data;
    });
    $route('/posts', function ($r) {
        return vps_posts(array('numberposts' => 20, 'paged' => max(1, (int) $r['page']),
            'category_name' => sanitize_title($r['cat']), 's' => sanitize_text_field($r['s']), 'suppress_filters' => false));
    });
    $route('/post', function ($r) {
        $p = get_post((int) $r['id']);
        if (!$p || $p->post_type !== 'post' || $p->post_status !== 'publish' || $p->post_password !== '') return new WP_Error('nf', 'not found', array('status' => 404));
        $text = trim(wp_strip_all_tags(strip_shortcodes($p->post_content)));
        return array('text' => html_entity_decode(wp_trim_words($text, 120), ENT_QUOTES, 'UTF-8'), 'date' => get_the_date('Y/m/d', $p));
    });
    $route('/events', function () { return get_option('vps_events', array()); });
});

/* اعلان: هر وقت برچسب «جدید» (1) یا «آپدیت» (2) روی مطلب منتشرشده بخورد */
function vps_event($meta_id, $post_id, $key, $value) {
    if ($key !== 'is_newpost' || !in_array((string) $value, array('1', '2'), true)) return;
    if (get_post_type($post_id) !== 'post' || get_post_status($post_id) !== 'publish') return;
    $events = get_option('vps_events', array());
    foreach ($events as $e) if ($e['post'] == $post_id && $e['type'] == $value && time() - $e['time'] < 3600) return;
    $events[] = array('id' => (int) (microtime(true) * 1000), 'post' => (int) $post_id, 'type' => (string) $value, 'time' => time(),
        'title' => html_entity_decode(get_the_title($post_id), ENT_QUOTES, 'UTF-8'), 'url' => get_permalink($post_id));
    update_option('vps_events', array_slice($events, -30), false);
    delete_transient('vps_home2');
}
add_action('added_post_meta', 'vps_event', 10, 4);
add_action('updated_post_meta', 'vps_event', 10, 4);
/* مطلب زمان‌بندی‌شده که برچسب دارد */
add_action('transition_post_status', function ($new, $old, $post) {
    if ($new === 'publish' && $old === 'future') vps_event(0, $post->ID, 'is_newpost', get_post_meta($post->ID, 'is_newpost', true));
}, 20, 3);

/* ورود و بازیابی رمز با شماره موبایل (فقط وقتی شماره متعلق به یک نفر باشد) */
function vps_user_by_phone($input) {
    $phone = preg_replace('/^(\+98|0098|98)/', '0', preg_replace('/[\s\-]/', '', (string) $input));
    if (!preg_match('/^09\d{9}$/', $phone)) return false;
    $u = get_users(array('meta_key' => 'karbar_phone', 'meta_value' => $phone, 'number' => 2));
    return count($u) === 1 ? $u[0] : false;
}
add_filter('authenticate', function ($user, $login, $pass) {
    if ($user instanceof WP_User) return $user;
    $u = vps_user_by_phone($login);
    return ($u && $pass !== '') ? wp_authenticate_username_password(null, $u->user_login, $pass) : $user;
}, 30, 3);
add_filter('lostpassword_user_data', function ($data) {
    if (!$data && isset($_POST['user_login'])) { $u = vps_user_by_phone(wp_unslash($_POST['user_login'])); if ($u) return $u; }
    return $data;
});
