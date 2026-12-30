# ASTA ENGINE (Phase 2 — Desktop Tablet Editor)

**ASTA ENGINE** هو محرك ألعاب ثلاثي الأبعاد أصلي ومستقل بالكامل لنظام Android، مبني بلغة **C++17** و**OpenGL ES 3.0** و**CMake** وطبقة تكامل **Kotlin + JNI + Jetpack Compose**.  
تُحوّل **المرحلة الثانية (Phase 2)** المحرك إلى **Desktop Professional Game Engine Editor** يعمل في الوضع الأفقي الإجباري (`sensorLandscape`) ومصمم خصيصًا لشاشات التابلت، مع أنظمة إضاءة وخامات PBR وظلال حقيقية في الزمن الفعلي.

---

## الأنظمة الفعلية في المرحلة الثانية

### أنظمة C++ / OpenGL ES 3.0 الأساسية
1. **ASTA Lighting System** — دعم **Directional Light** و**Point Lights (حتى 4)** و**Spot Lights (حتى 2)** و**Hemisphere Ambient Lighting** مع تحكم مباشر باللون والشدة والمدى وزوايا المخروط.
2. **ASTA PBR Material System (`renderer/Material`, `renderer/Texture`)** — تظليل **Cook-Torrance PBR** (توزيع GGX + Smith Geometry + Schlick Fresnel + ACES-like tone mapping) مع خصائص `Base Color`, `Metallic`, `Roughness`, `Normal Maps` (عبر TBN باستخدام `dFdx`/`dFdy`), `Emissive`, `UV Tiling`, ورفع صور **PNG/JPG/WEBP** كخامات OpenGL ES 3.0 مع Mipmaps.
3. **ASTA Real-Time Shadow System (`renderer/ShadowMap`)** — خريطة ظلال عمق حقيقية (`GL_DEPTH_COMPONENT24` مع بديل `16`) وتنعيم **3×3 PCF** مع إعدادات جودة قابلة للتعديل (`Off` / `Low 512` / `Medium 1024` / `High 2048`).
4. **ASTA Rendering & Primitives (`renderer/Renderer`, `renderer/Mesh`)** — تصيير ثنائي الممر (Shadow Depth Pass + Forward PBR Pass + Grid/Axes/Wireframe/Gizmo Overlay Pass)، مع توليد إجرائي لـ `Cube`, `Sphere`, `Plane`, `Cylinder`, `Cone` وقارئ ملفات **Wavefront `.obj`** الحقيقية.
5. **Camera & Raycast Picking (`renderer/Camera`, `math/Mat4`)** — التبديل بين **Perspective / Orthographic**، السحب لتدوير الكاميرا أو تحريك المجسم، التكبير والتحريك بإصبعين (`Pinch + Pan`)، وتحديد المجسمات باللمس داخل المشهد عبر **Ray-Sphere / Ray-AABB** باستخدام معكوس مصفوفة `ViewProjection`.
6. **Gizmos & Play/Stop** — مقابض ثلاثية الأبعاد (`Translate` / `Rotate` / `Scale`) مرسومة أعلى المجسم المحدد، وميزة `Play/Stop` التي تحفظ حالة المحرر قبل التشغيل وتستعيدها فور الإيقاف.

### واجهة Desktop Professional Editor (Landscape Tablet)
- **Top Toolbar**: شعار `ASTA`, قوائم `File`, `Edit`, `Window`, `Tools`, `Build`, `Help`، وأزرار `Save`, `Undo`, `Redo`, `Play/Stop`, `Settings`.
- **Center 3D Viewport**: شاشة ثلاثية الأبعاد كبيرة (مبنية بـ `TextureView` + `EGL14` لضمان أداء مستقر دون أخطاء `SurfaceSyncGroup`) مع أزرار `Perspective/Ortho`, `Lit/Unlit/Wire/Lit+Wire`, `Select/Move/Rotate/Scale`, `Grid`, `Axes`, `Gizmo`, `Focus`, `Reset`, `Maximize`.
- **Right Panel (قابل لتغيير العرض بالسحب)**:
  - **World Outliner**: بحث، تسلسل هرمي للمجموعات، إنشاء مجسمات/أضواء/مجلدات، إخفاء/إظهار، نسخ وحذف.
  - **Details / Material / Lighting Inspector**: تعديل `Location / Rotation / Scale`, الظلال، الخامات PBR، استيراد خرائط الألوان/النورمال، والتحكم في الإضاءة وجودة الظلال.
- **Bottom Panel (قابل لتغيير الارتفاع بالسحب)**:
  - **Content Browser**: هيكل مجلدات `Assets` (`Meshes`, `Materials`, `Textures`, `Models`, `Audio`, `Blueprints`, `Scenes`)، إنشاء مجلدات وخامات، إعادة تسمية وحذف، استيراد ملفات حقيقية (`PNG/JPG/OBJ`) عبر Storage Access Framework دون صلاحيات تخزين واسعة، وحفظ/فتح المشاهد بصيغة `.asta` JSON.

---

## البناء والتشغيل

- **NDK**: `28.2.13676358`
- **CMake**: `3.22.1`
- **OpenGL ES**: `3.0+` (API 24+)

```bash
./gradlew assembleDebug
```
