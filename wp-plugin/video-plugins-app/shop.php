<?php
if (!defined('ABSPATH')) exit;

function vps_uid($r) {
    $p = explode('.', (string) $r->get_header('x_vp_token'), 2);
    if (count($p) !== 2) return 0;
    foreach ((array) get_user_meta((int) $p[0], 'vps_tokens', true) as $hash => $exp)
        if ($exp > time() && hash_equals((string) $hash, hash('sha256', $p[1]))) return (int) $p[0];
    return 0;
}
function vps_token($uid) {
    $secret = wp_generate_password(40, false);
    $all = array_filter((array) get_user_meta($uid, 'vps_tokens', true), function ($e) { return $e > time(); });
    $all[hash('sha256', $secret)] = time() + 90 * DAY_IN_SECONDS;
    update_user_meta($uid, 'vps_tokens', array_slice($all, -5, null, true));
    return $uid . '.' . $secret;
}
function vps_limited($bucket, $max) {
    $key = 'vps_' . $bucket . md5(isset($_SERVER['REMOTE_ADDR']) ? $_SERVER['REMOTE_ADDR'] : '');
    $n = (int) get_transient($key);
    set_transient($key, $n + 1, 15 * MINUTE_IN_SECONDS);
    return $n >= $max;
}
function vps_err($m, $code = 400) { return new WP_Error('vps', $m, array('status' => $code)); }
function vps_download_of($post_id) {
    $ids = get_posts(array('post_type' => 'download', 'post_status' => 'publish', 'meta_key' => '_epcl_main_post_id', 'meta_value' => $post_id, 'fields' => 'ids', 'numberposts' => 1));
    if (!$ids) $ids = get_posts(array('post_type' => 'download', 'post_status' => 'publish', 'name' => get_post_field('post_name', $post_id), 'fields' => 'ids', 'numberposts' => 1));
    return $ids ? (int) $ids[0] : 0;
}
function vps_owned($uid, $download) { return $uid && function_exists('edd_has_user_purchased') && edd_has_user_purchased($uid, $download); }

add_action('rest_api_init', function () {
    $route = function ($method, $path, $cb) { register_rest_route('vpapp/v1', $path, array('methods' => $method, 'callback' => $cb, 'permission_callback' => '__return_true')); };

    $route('GET', '/post', function ($r) {
        $p = get_post((int) $r['id']);
        if (!$p || $p->post_type !== 'post' || $p->post_status !== 'publish' || $p->post_password !== '') return vps_err('مطلب پیدا نشد', 404);
        $GLOBALS['post'] = $p; setup_postdata($p);
        $meta = (array) get_post_meta($p->ID, '_epcl_desc_data', true);
        $gallery = array();
        if (!empty($meta['test_image'])) foreach (explode(',', $meta['test_image']) as $id) { $u = wp_get_attachment_image_url((int) $id, 'large'); if ($u) $gallery[] = $u; }
        $d = vps_download_of($p->ID); $options = array();
        if ($d) {
            if (edd_has_variable_prices($d)) foreach (edd_get_variable_prices($d) as $k => $v) $options[] = array('id' => (int) $k, 'name' => $v['name'], 'price' => (float) $v['amount']);
            else $options[] = array('id' => -1, 'name' => '', 'price' => (float) edd_get_download_price($d));
        }
        $out = vps_item($p) + array('html' => apply_filters('the_content', $p->post_content), 'date' => get_the_date('Y/m/d', $p), 'gallery' => $gallery,
            'demo' => isset($meta['demo_link']) ? $meta['demo_link'] : '', 'updated' => isset($meta['last_update']) ? $meta['last_update'] : '',
            'download' => $d, 'options' => $options, 'owned' => $d ? (bool) vps_owned(vps_uid($r), $d) : false);
        $info = array();
        foreach (array('last_update' => 'آخرین آپدیت', 'software' => 'برای نرم‌افزارهای', 'file_size' => 'حجم فایل', 'file_extension' => 'پسوند فایل', 'developer' => 'سازنده',
            'tutorial_time' => 'زمان آموزش', 'tutorial_language' => 'زبان آموزش', 'file_count' => 'تعداد فایل') as $k => $label)
            if (!empty($meta[$k])) $info[] = array($label, wp_strip_all_tags($meta[$k]));
        $info[] = array('آموزش نصب', 'دارد');
        $related = array();
        $cats = wp_get_post_categories($p->ID);
        if ($cats) $related = vps_posts(array('numberposts' => 6, 'category__in' => $cats, 'post__not_in' => array($p->ID)));
        $comments = array();
        foreach (get_comments(array('post_id' => $p->ID, 'status' => 'approve', 'type' => 'comment', 'number' => 30)) as $c)
            $comments[] = array('name' => $c->comment_author, 'text' => wp_strip_all_tags($c->comment_content), 'reply' => (bool) $c->comment_parent);
        $tags = wp_get_post_tags($p->ID, array('fields' => 'names'));
        $out += array('info' => $info, 'tutorial' => isset($meta['tutorial']) ? trim($meta['tutorial']) : '', 'music' => isset($meta['music_demo']) ? $meta['music_demo'] : '',
            'related' => $related, 'comments' => $comments, 'tags' => $tags);
        wp_reset_postdata();
        return $out;
    });

    $route('POST', '/login', function ($r) {
        if (vps_limited('login', 10)) return vps_err('تلاش زیاد؛ چند دقیقه بعد دوباره امتحان کنید', 429);
        $u = wp_authenticate(trim((string) $r['user']), (string) $r['pass']);
        if (is_wp_error($u)) return vps_err('نام کاربری یا رمز درست نیست', 403);
        return array('token' => vps_token($u->ID), 'name' => $u->display_name);
    });
    $route('POST', '/register', function ($r) {
        if (!get_option('users_can_register')) return vps_err('ثبت‌نام در سایت بسته است');
        if (vps_limited('reg', 5)) return vps_err('تلاش زیاد؛ بعدا امتحان کنید', 429);
        $email = sanitize_email($r['user']); $pass = (string) $r['pass']; $phone = preg_replace('/\D/', '', (string) $r['phone']);
        if (!is_email($email) || strlen($pass) < 8 || !preg_match('/^09\d{9}$/', $phone)) return vps_err('ایمیل، موبایل (09...) و رمز حداقل ۸ حرفی لازم است');
        if (vps_user_by_phone($phone)) return vps_err('این شماره قبلا ثبت شده');
        $id = wp_create_user($email, $pass, $email);
        if (is_wp_error($id)) return vps_err('این ایمیل قبلا ثبت شده');
        update_user_meta($id, 'karbar_phone', $phone);
        return array('token' => vps_token($id), 'name' => $email);
    });
    $route('POST', '/forgot', function ($r) {
        if (vps_limited('forgot', 5)) return vps_err('تلاش زیاد؛ بعدا امتحان کنید', 429);
        $login = trim((string) $r['user']); $u = vps_user_by_phone($login);
        retrieve_password($u ? $u->user_login : $login);
        return array('message' => 'اگر حسابی با این مشخصات باشد، لینک رمز به ایمیل آن فرستاده شد');
    });

    $route('GET', '/purchases', function ($r) {
        $uid = vps_uid($r);
        $query = array('status__in' => array('complete'), 'type' => 'sale', 'number' => 100);
        $orders = $uid ? edd_get_orders($query + array('user_id' => $uid)) : array();
        if (!$uid) {
            if ($r->get_header('x_vp_token')) return vps_err('دوباره وارد شوید', 401);
            /* خریدهای بدون ورود: فقط گوشی‌ای که خرید کرده کلید آن را دارد */
            $claims = array_slice(array_filter(explode(',', (string) $r->get_header('x_vp_claim'))), 0, 20);
            if ($claims) $orders = edd_get_orders($query + array('meta_query' => array(array('key' => 'vps_claim', 'value' => array_map(function ($c) { return hash('sha256', $c); }, $claims), 'compare' => 'IN'))));
        }
        $out = array();
        foreach ($orders as $o) {
            foreach ($o->get_items() as $item) {
                $files = array();
                foreach (edd_get_download_files($item->product_id, $item->price_id) as $key => $f)
                    $files[] = array('name' => $f['name'] ? $f['name'] : basename($f['file']), 'url' => edd_get_download_file_url($o->payment_key, $o->email, $key, $item->product_id, $item->price_id));
                $out[] = array('title' => $item->product_name, 'date' => wp_date('Y/m/d', strtotime($o->date_created . ' UTC')), 'files' => $files);
            }
        }
        return $out;
    });

    $route('POST', '/comment', function ($r) {
        $uid = vps_uid($r); $post = (int) $r['post']; $text = trim(sanitize_textarea_field($r['text']));
        if (!$uid) return vps_err('دوباره وارد شوید', 401);
        if ($text === '' || get_post_status($post) !== 'publish' || !comments_open($post)) return vps_err('ارسال دیدگاه ممکن نیست');
        $u = get_userdata($uid); wp_set_current_user($uid);
        $done = wp_new_comment(array('comment_post_ID' => $post, 'comment_content' => $text, 'user_id' => $uid, 'comment_author' => $u->display_name,
            'comment_author_email' => $u->user_email, 'comment_author_url' => '', 'comment_type' => 'comment', 'comment_parent' => 0), true);
        return is_wp_error($done) ? vps_err(wp_strip_all_tags($done->get_error_message())) : array('message' => 'دیدگاه ثبت شد و بعد از تأیید نمایش داده می‌شود');
    });

    /* لینک یک‌بارمصرف پرداخت */
    $route('POST', '/pay', function ($r) {
        $uid = vps_uid($r); $d = (int) $r['download'];
        $guest = array();
        if (!$uid) {
            if ($r->get_header('x_vp_token')) return vps_err('دوباره وارد شوید', 401);
            if (vps_limited('pay', 10)) return vps_err('تلاش زیاد؛ چند دقیقه بعد امتحان کنید', 429);
            $email = sanitize_email($r['email']); $phone = preg_replace('/\D/', '', (string) $r['phone']); $claim = (string) $r['claim'];
            if (!is_email($email) || !preg_match('/^09\d{9}$/', $phone) || strlen($claim) < 32) return vps_err('ایمیل و شماره موبایل (09...) را درست وارد کنید');
            $guest = array('e' => $email, 'ph' => $phone, 'c' => hash('sha256', $claim));
        }
        if (get_post_type($d) !== 'download' || get_post_status($d) !== 'publish') return vps_err('محصول قابل خرید نیست');
        $key = wp_generate_password(32, false);
        set_transient('vps_pay_' . $key, array('u' => $uid, 'd' => $d, 'p' => (int) $r['price']) + $guest, 5 * MINUTE_IN_SECONDS);
        return array('url' => add_query_arg('vps_pay', $key, home_url('/')), 'success' => edd_get_success_page_uri(), 'failed' => edd_get_failed_transaction_uri());
    });
});

add_action('template_redirect', function () {
    if (empty($_GET['vps_pay'])) return;
    $key = 'vps_pay_' . preg_replace('/[^A-Za-z0-9]/', '', wp_unslash($_GET['vps_pay']));
    $data = get_transient($key);
    if (!$data) wp_die('این لینک پرداخت منقضی شده است');
    delete_transient($key);
    nocache_headers();
    if ($data['u']) { $u = get_userdata($data['u']); $phone = get_user_meta($u->ID, 'karbar_phone', true); }
    else {
        $name = strstr($data['e'], '@', true);
        $u = (object) array('ID' => 0, 'user_email' => $data['e'], 'first_name' => $name, 'last_name' => '', 'display_name' => $name);
        $phone = $data['ph']; $claim = $data['c'];
        add_action('edd_built_order', function ($order_id) use ($claim) { edd_add_order_meta($order_id, 'vps_claim', $claim); });
    }
    $d = $data['d']; $options = array(); $price = (float) edd_get_download_price($d);
    if (edd_has_variable_prices($d)) {
        $prices = edd_get_variable_prices($d);
        if (!isset($prices[$data['p']])) wp_die('گزینه قیمت نامعتبر است');
        $price = (float) $prices[$data['p']]['amount']; $options = array('price_id' => $data['p']);
    }
    $gateway = $price > 0 ? edd_get_default_gateway() : 'manual';
    if ($price > 0) foreach (array_keys(edd_get_enabled_payment_gateways()) as $g) if (stripos($g, 'zarin') !== false) $gateway = $g;
    $_POST['edd_phone'] = $phone;
    edd_send_to_gateway($gateway, array(
        'price' => $price, 'subtotal' => $price, 'discount' => 0, 'tax' => 0, 'fees' => array(), 'date' => current_time('mysql'),
        'user_email' => $u->user_email, 'purchase_key' => strtolower(md5(wp_generate_password(32))), 'currency' => edd_get_currency(),
        'post_data' => array('edd_phone' => $_POST['edd_phone'], 'edd-gateway' => $gateway), 'card_info' => array(), 'gateway' => $gateway,
        'user_info' => array('id' => $u->ID, 'email' => $u->user_email, 'first_name' => $u->first_name ? $u->first_name : $u->display_name, 'last_name' => $u->last_name, 'discount' => 'none', 'address' => array()),
        'downloads' => array(array('id' => $d, 'options' => $options, 'quantity' => 1)),
        'cart_details' => array(array('name' => get_the_title($d), 'id' => $d, 'item_number' => array('id' => $d, 'options' => $options, 'quantity' => 1),
            'item_price' => $price, 'quantity' => 1, 'discount' => 0, 'subtotal' => $price, 'tax' => 0, 'fees' => array(), 'price' => $price)),
    ));
    exit;
});
